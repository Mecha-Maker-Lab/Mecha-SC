// منطق الخادم على محاكي Firestore الحقيقي مع Google Play وهمي.
import { before, beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
import { ApiError, Service } from "../../src/service";
import { PlayApi, ProductPurchase, SubscriptionPurchase } from "../../src/play";
import { DAY_MS } from "../../src/config";
import { testKey } from "../unit/vector";

const PROJECT = "demo-super-controller";
initializeApp({ projectId: PROJECT });
const db = getFirestore();

class FakePlay implements PlayApi {
  products = new Map<string, ProductPurchase>();
  subs = new Map<string, SubscriptionPurchase>();
  acks: string[] = [];
  async getProduct(_p: string, t: string) { return this.products.get(t) ?? null; }
  async acknowledgeProduct(_p: string, t: string) {
    // مثل Google Play: بعد التأكيد تصبح الحالة 1
    this.acks.push(t);
    const p = this.products.get(t);
    if (p) this.products.set(t, { ...p, acknowledgementState: 1 });
  }
  async getSubscription(t: string) { return this.subs.get(t) ?? null; }
  async acknowledgeSubscription(_p: string, t: string) { this.acks.push(t); }
}

let clock = Date.UTC(2026, 11, 21, 10);
let play: FakePlay;
let svc: Service;
const decode = (e: { payload: string }) => JSON.parse(Buffer.from(e.payload, "base64url").toString("utf8"));
const rejects = (p: Promise<unknown>, code: string) => assert.rejects(p, (e) => e instanceof ApiError && e.code === code);
const sub = (productId: string, state = "SUBSCRIPTION_STATE_ACTIVE"): SubscriptionPurchase => ({
  subscriptionState: state,
  acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
  lineItems: [{ productId, expiryTime: new Date(clock + 30 * DAY_MS).toISOString() }],
});

before(async () => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, "run through firebase emulators:exec");
});

beforeEach(async () => {
  await fetch(`http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: "DELETE" });
  play = new FakePlay();
  const key = testKey();
  svc = new Service(db, play, () => key, () => clock);
});

test("an install binds to one user only", async () => {
  await svc.bindInstall("u1", "install-aaaaaaaa");
  await svc.bindInstall("u1", "install-aaaaaaaa");
  await rejects(svc.bindInstall("u2", "install-aaaaaaaa"), "install_conflict");
  await rejects(svc.bindInstall("u1", "x"), "invalid_install");
  await svc.bindInstall("u3", "install-aaaaaaaa", true);
  await rejects(svc.bindInstall("u1", "install-aaaaaaaa"), "install_conflict");
});

test("rate limit per minute", async () => {
  const cfg = { ...(await svc.config()), requestsPerMinute: 2 };
  await svc.rateLimit("u1", cfg);
  await svc.rateLimit("u1", cfg);
  await rejects(svc.rateLimit("u1", cfg), "rate_limited");
  clock += 60_000;
  await svc.rateLimit("u1", cfg);
});

test("free user: entitlement and lease of 20, spends accepted once and capped", async () => {
  const ent = decode(await svc.entitlement("u1", "install-1"));
  assert.equal(ent.tier, "NONE");
  assert.equal(ent.balance, 20);
  const lease = decode(await svc.lease("u1", "install-1"));
  assert.equal(lease.allowance, 20);
  const spends = Array.from({ length: 22 }, (_, i) => ({ runId: `r${i}`, leaseId: lease.leaseId }));
  const accepted = await svc.reconcile("u1", spends);
  assert.equal(accepted.length, 20);
  // إعادة الإرسال نفسه مقبولة دون خصم مزدوج
  assert.equal((await svc.reconcile("u1", spends.slice(0, 3))).length, 3);
  await rejects(svc.reconcile("u1", [{ runId: "r", leaseId: lease.leaseId }].concat(Array(200).fill({ runId: "x", leaseId: "y" }))), "invalid_request");
});

test("a new lease refunds what the old one did not spend", async () => {
  await svc.verifyPurchase("u1", "install-1", "sc_tokens_500", seedPack(play, "t-pack"));
  const first = decode(await svc.lease("u1", "install-1"));
  assert.equal(first.allowance, 520);
  await svc.reconcile("u1", [{ runId: "a", leaseId: first.leaseId }]);
  const second = decode(await svc.lease("u1", "install-1"));
  assert.equal(second.allowance, 519);
  // صرف متأخر على الإيجار المغلق يُخصم من الرصيد
  assert.equal((await svc.reconcile("u1", [{ runId: "late", leaseId: first.leaseId }])).length, 1);
  const user = (await db.collection("users").doc("u1").get()).data()!;
  assert.equal(user.balance, 0);
});

function seedPack(p: FakePlay, token: string) {
  p.products.set(token, { purchaseState: 0, acknowledgementState: 0, consumptionState: 0 });
  return token;
}

test("token pack is credited once, acknowledged, and cannot move to another user", async () => {
  seedPack(play, "t1");
  const ent = decode(await svc.verifyPurchase("u1", "install-1", "sc_tokens_2000", "t1"));
  assert.equal(ent.balance, 2000 + 20);
  await svc.verifyPurchase("u1", "install-1", "sc_tokens_2000", "t1");
  assert.equal(decode(await svc.entitlement("u1", "install-1")).balance, 2020);
  assert.deepEqual(play.acks, ["t1"]);
  await rejects(svc.verifyPurchase("u2", "install-2", "sc_tokens_2000", "t1"), "purchase_owned_elsewhere");
  play.products.set("pending", { purchaseState: 2, acknowledgementState: 0, consumptionState: 0 });
  await rejects(svc.verifyPurchase("u1", "install-1", "sc_tokens_500", "pending"), "purchase_pending");
  await rejects(svc.verifyPurchase("u1", "install-1", "sc_tokens_500", "missing"), "purchase_invalid");
  await rejects(svc.verifyPurchase("u1", "install-1", "nope", "t1"), "unknown_product");
});

test("subscription follows the latest user and refunds/revocations remove it", async () => {
  play.subs.set("s1", sub("sc_pro"));
  assert.equal(decode(await svc.verifyPurchase("u1", "install-1", "sc_pro", "s1")).tier, "PRO");
  const lease = decode(await svc.lease("u1", "install-1"));
  assert.equal(lease.unlimited, true);
  // استعادة على هاتف آخر تنقل الاشتراك
  assert.equal(decode(await svc.verifyPurchase("u2", "install-2", "sc_pro", "s1")).tier, "PRO");
  assert.equal(decode(await svc.entitlement("u1", "install-1")).tier, "NONE");
  await svc.handleRtdn({ subscriptionNotification: { notificationType: 12, purchaseToken: "s1", subscriptionId: "sc_pro" } });
  assert.equal(decode(await svc.entitlement("u2", "install-2")).tier, "NONE");
  play.subs.set("s2", sub("sc_basic", "SUBSCRIPTION_STATE_EXPIRED"));
  await rejects(svc.verifyPurchase("u1", "install-1", "sc_basic", "s2"), "subscription_inactive");
});

test("advanced grants 1000 monthly tokens", async () => {
  play.subs.set("s3", sub("sc_advanced"));
  const ent = decode(await svc.verifyPurchase("u1", "install-1", "sc_advanced", "s3"));
  assert.equal(ent.tier, "ADVANCED");
  assert.equal(ent.balance, 1000 + 40);
});

test("voided pack deducts the tokens", async () => {
  await svc.verifyPurchase("u1", "install-1", "sc_tokens_500", seedPack(play, "t2"));
  await svc.handleRtdn({ voidedPurchaseNotification: { purchaseToken: "t2" } });
  await svc.handleRtdn({ voidedPurchaseNotification: { purchaseToken: "t2" } });
  assert.equal(decode(await svc.entitlement("u1", "install-1")).balance, 20);
});

test("ad rewards are idempotent per transaction and need a known install", async () => {
  assert.equal(await svc.reward("tx1", "install-1", "TOKENS_30"), false);
  await svc.bindInstall("u1", "install-1");
  assert.equal(await svc.reward("tx1", "install-1", "TOKENS_30"), true);
  assert.equal(await svc.reward("tx1", "install-1", "TOKENS_30"), true);
  assert.equal(decode(await svc.entitlement("u1", "install-1")).balance, 50);
});

test("signed remote config merges stored values", async () => {
  await db.collection("config").doc("app").set({ dailyFreeTokens: 25 });
  const cfg = decode(await svc.signedConfig());
  assert.equal(cfg.kind, "config");
  assert.equal(cfg.dailyFreeTokens, 25);
});
