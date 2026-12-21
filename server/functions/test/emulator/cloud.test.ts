// ربط المنصات السحابية على Firestore: حالة لمرة واحدة، ورموز مشفّرة، وتحديث تلقائي، وعزل المستخدمين.
import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import type { Request, Response } from "express";
import { getApps, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { CloudAuthError, CloudPlatform, CloudTokens } from "../../src/cloud";
import { CloudService } from "../../src/cloudService";
import { makeApi } from "../../src/http";
import { Service } from "../../src/service";
import { testKey } from "../unit/vector";

const PROJECT = "demo-super-controller";
if (!getApps().length) initializeApp({ projectId: PROJECT });
const db = getFirestore();

/** منصة وهمية: الرمز ينتهي حسب الطلب، وتسجّل التحديثات. */
class FakePlatform implements CloudPlatform {
  refreshes = 0;
  rejectAccess = "";
  failRefresh = false;
  authorizeUrl = (state: string) => `https://platform.example/auth?state=${state}`;
  exchange = async (code: string): Promise<CloudTokens> => {
    if (code === "bad") throw new CloudAuthError("denied");
    return { access: "a0", refresh: "r0", expiresAt: Date.now() + 3600_000 };
  };
  refresh = async (t: CloudTokens): Promise<CloudTokens> => {
    if (this.failRefresh) throw new CloudAuthError("refresh");
    this.refreshes++;
    return { ...t, access: `a${this.refreshes}`, expiresAt: Date.now() + 3600_000 };
  };
  devices = async (t: CloudTokens) => {
    if (t.access === this.rejectAccess) throw new CloudAuthError("expired");
    return [{ id: "d1", name: `Lamp ${t.access}`, kind: "LIGHT" as const, on: true }];
  };
  command = async () => {};
  scenes = async () => [];
  runScene = async () => {};
}

let platform: FakePlatform;
let cloud: CloudService;

beforeEach(async () => {
  await fetch(`http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: "DELETE" });
  platform = new FakePlatform();
  cloud = new CloudService(db, { smartthings: platform }, randomBytes(32));
});

const stateOf = (url: string) => new URL(url).searchParams.get("state")!;

test("linking stores sealed tokens once per state", async () => {
  assert.deepEqual(cloud.configured(), ["smartthings"]);
  const state = stateOf(await cloud.start("u1", "smartthings"));
  assert.equal(await cloud.callback(state, "code"), "smartthings");
  const doc = await db.collection("cloudLinks").doc("u1_smartthings").get();
  assert.ok(doc.exists);
  assert.ok(!JSON.stringify(doc.data()).includes("a0"));
  // الحالة لا تُستعمل مرتين
  await assert.rejects(cloud.callback(state, "code"), { code: "invalid_state" });
  await assert.rejects(cloud.start("u1", "tuya"), { code: "cloud_not_configured" });
  await assert.rejects(cloud.start("u1", "alexa"), { code: "invalid_platform" });
});

test("expired state and denied consent are rejected", async () => {
  const late = new CloudService(db, { smartthings: platform }, randomBytes(32), () => Date.now() - 11 * 60_000);
  const state = stateOf(await late.start("u1", "smartthings"));
  await assert.rejects(cloud.callback(state, "code"), { code: "invalid_state" });
  const s2 = stateOf(await cloud.start("u1", "smartthings"));
  await assert.rejects(cloud.callback(s2, "bad"), { code: "cloud_denied" });
});

test("rejected token is refreshed once, then relink is asked", async () => {
  await cloud.callback(stateOf(await cloud.start("u1", "smartthings")), "code");
  platform.rejectAccess = "a0";
  assert.equal((await cloud.devices("u1", "smartthings"))[0].name, "Lamp a1");
  assert.equal(platform.refreshes, 1);
  // الرمز الجديد محفوظ: لا تحديث آخر
  assert.equal((await cloud.devices("u1", "smartthings"))[0].name, "Lamp a1");
  assert.equal(platform.refreshes, 1);
  platform.rejectAccess = "a1";
  platform.failRefresh = true;
  await assert.rejects(cloud.devices("u1", "smartthings"), { code: "cloud_relink" });
});

test("users are isolated and unlink deletes tokens", async () => {
  await cloud.callback(stateOf(await cloud.start("u1", "smartthings")), "code");
  await assert.rejects(cloud.devices("u2", "smartthings"), { code: "cloud_not_linked" });
  await cloud.unlink("u1", "smartthings");
  assert.equal((await db.collection("cloudLinks").doc("u1_smartthings").get()).exists, false);
  await assert.rejects(cloud.devices("u1", "smartthings"), { code: "cloud_not_linked" });
});

test("http: platforms list and the callback reopens the app", async () => {
  const verifiers = { appCheck: async (t: string) => t === "ok", idToken: async (t: string) => ({ uid: t, linked: false }) };
  const nullPlay = { getProduct: async () => null, acknowledgeProduct: async () => {}, getSubscription: async () => null, acknowledgeSubscription: async () => {} };
  const key = testKey();
  const api = makeApi(new Service(db, nullPlay, () => key), verifiers, async () => new Map(), cloud);
  const call = async (method: string, path: string, query: Record<string, string> = {}, body: unknown = {}) => {
    const headers: Record<string, string> = { "x-firebase-appcheck": "ok", authorization: "Bearer u1", "x-install-id": "install-1" };
    const req = { method, path, query, originalUrl: path, body, header: (n: string) => headers[n.toLowerCase()] } as unknown as Request;
    const out = { status: 0, body: undefined as unknown, location: "" };
    const res = {
      status(s: number) { out.status = s; return this; },
      set() { return this; },
      json(b: unknown) { out.body = b; return this; },
      redirect(s: number, l: string) { out.status = s; out.location = l; return this; },
    } as unknown as Response;
    await api(req, res);
    return out;
  };
  assert.deepEqual((await call("POST", "/v1/cloud/platforms")).body, { platforms: ["smartthings"] });
  const start = await call("POST", "/v1/cloud/start", {}, { platform: "smartthings" });
  const state = stateOf((start.body as { url: string }).url);
  const back = await call("GET", "/v1/cloud/callback", { state, code: "code" });
  assert.equal(back.status, 302);
  assert.equal(back.location, "supercontroller://cloud?result=ok&platform=smartthings");
  const again = await call("GET", "/v1/cloud/callback", { state, code: "code" });
  assert.equal(again.location, "supercontroller://cloud?result=error&code=invalid_state");
  const devices = await call("POST", "/v1/cloud/devices", {}, { platform: "smartthings" });
  assert.equal((devices.body as { devices: unknown[] }).devices.length, 1);
  assert.equal((await call("POST", "/v1/cloud/command", {}, { platform: "smartthings", deviceId: "d1", attribute: "power" })).status, 400);
});
