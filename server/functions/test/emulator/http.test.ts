// طبقة HTTP: App Check والهوية وربط التثبيت ورموز الأخطاء ومسار SSV.
import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { generateKeyPairSync, sign } from "node:crypto";
import type { Request, Response } from "express";
import { getApps, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { makeApi } from "../../src/http";
import { Service } from "../../src/service";
import { testKey } from "../unit/vector";

const PROJECT = "demo-super-controller";
if (!getApps().length) initializeApp({ projectId: PROJECT });
const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "prime256v1" });
const ssvKeys = async () => new Map([["1", publicKey.export({ format: "pem", type: "spki" }).toString()]]);
const verifiers = {
  appCheck: async (t: string) => t === "ok",
  idToken: async (t: string) => (t.startsWith("uid:") ? { uid: t.slice(4).replace(/^g:/, ""), linked: t.startsWith("uid:g:") } : null),
};
const nullPlay = { getProduct: async () => null, acknowledgeProduct: async () => {}, getSubscription: async () => null, acknowledgeSubscription: async () => {} };
const key = testKey();
const api = makeApi(new Service(getFirestore(), nullPlay, () => key), verifiers, ssvKeys);

async function call(method: string, url: string, headers: Record<string, string> = {}, body: unknown = {}) {
  const lower = Object.fromEntries(Object.entries(headers).map(([k, v]) => [k.toLowerCase(), v]));
  const req = { method, path: url.split("?")[0], originalUrl: url, body, header: (n: string) => lower[n.toLowerCase()] } as unknown as Request;
  const out = { status: 0, body: undefined as unknown };
  const res = {
    status(s: number) { out.status = s; return this; },
    set() { return this; },
    json(b: unknown) { out.body = b; return this; },
  } as unknown as Response;
  await api(req, res);
  return out;
}
const auth = (uid: string, install: string) => ({ "X-Firebase-AppCheck": "ok", Authorization: `Bearer uid:${uid}`, "X-Install-Id": install });

beforeEach(async () => {
  await fetch(`http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: "DELETE" });
});

test("requests need App Check and a Firebase user", async () => {
  assert.deepEqual(await call("POST", "/v1/entitlement"), { status: 401, body: { error: "app_check_failed" } });
  assert.deepEqual(await call("POST", "/v1/entitlement", { "X-Firebase-AppCheck": "ok" }), { status: 401, body: { error: "unauthenticated" } });
  assert.equal((await call("POST", "/v1/nope", auth("u1", "install-1"))).status, 404);
  assert.equal((await call("GET", "/v1/entitlement", auth("u1", "install-1"))).status, 404);
});

test("entitlement envelope, and another user cannot reuse the install", async () => {
  const ok = await call("POST", "/v1/entitlement", auth("u1", "install-1"));
  assert.equal(ok.status, 200);
  assert.ok((ok.body as { envelope: { sig: string } }).envelope.sig);
  assert.deepEqual(await call("POST", "/v1/lease", auth("u2", "install-1")), { status: 403, body: { error: "install_conflict" } });
  // حساب Google مرتبط يستعيد التثبيت (إعادة تثبيت أو هاتف جديد)
  assert.equal((await call("POST", "/v1/entitlement", auth("g:u3", "install-1"))).status, 200);
  assert.equal((await call("POST", "/v1/entitlement", auth("u1", "install-1"))).status, 403);
});

test("reconcile and purchase errors map to codes", async () => {
  const lease = await call("POST", "/v1/lease", auth("u1", "install-1"));
  const leaseId = JSON.parse(Buffer.from((lease.body as { envelope: { payload: string } }).envelope.payload, "base64url").toString()).leaseId;
  assert.deepEqual(await call("POST", "/v1/lease/reconcile", auth("u1", "install-1"), { spends: [{ runId: "r1", leaseId }] }), { status: 200, body: { accepted: ["r1"] } });
  assert.deepEqual(await call("POST", "/v1/purchases/verify", auth("u1", "install-1"), { productId: "sc_pro", purchaseToken: "t" }), {
    status: 402,
    body: { error: "purchase_invalid" },
  });
});

test("AdMob SSV callback grants once with a valid signature", async () => {
  await call("POST", "/v1/entitlement", auth("u1", "install-1"));
  const q = "ad_network=1&ad_unit=2&custom_data=TOKENS_30&reward_amount=1&reward_item=t&timestamp=1&transaction_id=tx9&user_id=install-1";
  const sig = sign("sha256", Buffer.from(q), { key: privateKey, dsaEncoding: "der" }).toString("base64url");
  assert.deepEqual(await call("GET", `/v1/rewards/ssv?${q}&signature=${sig}&key_id=1`), { status: 200, body: { granted: true } });
  assert.equal((await call("GET", `/v1/rewards/ssv?${q.replace("tx9", "tx10")}&signature=${sig}&key_id=1`)).status, 400);
  const ent = await call("POST", "/v1/entitlement", auth("u1", "install-1"));
  assert.equal(JSON.parse(Buffer.from((ent.body as { envelope: { payload: string } }).envelope.payload, "base64url").toString()).balance, 50);
});
