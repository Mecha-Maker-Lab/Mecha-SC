import { test } from "node:test";
import assert from "node:assert/strict";
import { applyOps, freshAccount, grantReward, normalize, periodAt } from "../src/ledger";
import { DEFAULT_CATALOG, parseCatalog, planById } from "../src/plans";

const DAY = 86_400_000;
const T0 = Date.UTC(2026, 0, 1);
const free = planById(DEFAULT_CATALOG, "free");

test("weekly period advances in whole weeks", () => {
  const p = periodAt(T0, "WEEKLY", T0 + 15 * DAY);
  assert.equal(p.start, T0 + 14 * DAY);
  assert.equal(p.next, T0 + 21 * DAY);
});

test("monthly period uses calendar months in UTC", () => {
  assert.equal(periodAt(Date.UTC(2026, 0, 31), "MONTHLY", Date.UTC(2026, 1, 10)).next, Date.UTC(2026, 1, 28) + 3 * DAY);
});

test("ops deduct once each and never below zero", () => {
  const acc = { ...freshAccount(free, T0), remaining: 2 };
  const ops = [1, 2, 3].map((i) => ({ id: `op${i}`, at: T0 + i }));
  const r = applyOps(acc, ops, T0 + 10);
  assert.equal(r.account.remaining, 0);
  assert.deepEqual(r.acknowledged, ["op1", "op2", "op3"]);
  const again = applyOps(r.account, ops, T0 + 20);
  assert.equal(again.account.remaining, 0);
  assert.deepEqual(again.acknowledged, ["op1", "op2", "op3"]);
});

test("duplicate op is not deducted twice", () => {
  const acc = freshAccount(free, T0);
  const r1 = applyOps(acc, [{ id: "a", at: T0 + 1 }], T0 + 2);
  const r2 = applyOps(r1.account, [{ id: "a", at: T0 + 1 }], T0 + 3);
  assert.equal(r2.account.remaining, 49);
});

test("ops from before the current period are acknowledged but free", () => {
  const acc = normalize(freshAccount(free, T0), DEFAULT_CATALOG, T0 + 8 * DAY);
  const r = applyOps(acc, [{ id: "old", at: T0 + DAY }], T0 + 8 * DAY);
  assert.equal(r.account.remaining, 50);
  assert.deepEqual(r.acknowledged, ["old"]);
});

test("reset refills quota and drops unused rewards", () => {
  const acc = grantReward({ ...freshAccount(free, T0), remaining: 3 }, 10);
  assert.equal(acc.remaining, 13);
  assert.equal(normalize(acc, DEFAULT_CATALOG, T0 + 7 * DAY).remaining, 50);
});

test("expired subscription falls back to free plan", () => {
  const cat = parseCatalog(
    JSON.stringify({ freePlanId: "free", plans: [{ id: "free", quota: 50, period: "WEEKLY" }, { id: "pro", quota: null, productId: "oztok_pro" }] }),
    "15",
  );
  const pro = freshAccount(planById(cat, "pro"), T0, { productId: "oztok_pro", purchaseToken: "t", expiry: T0 + DAY });
  assert.equal(pro.unlimited, true);
  const later = normalize(pro, cat, T0 + 2 * DAY);
  assert.equal(later.planId, "free");
  assert.equal(later.remaining, 50);
  assert.equal(later.subscription, null);
});

test("unlimited plan ignores deductions and rewards", () => {
  const acc = { ...freshAccount(free, T0), unlimited: true };
  assert.equal(applyOps(acc, [{ id: "x", at: T0 + 1 }], T0 + 2).account.remaining, acc.remaining);
  assert.equal(grantReward(acc, 10).remaining, acc.remaining);
});

test("invalid remote config falls back", () => {
  assert.deepEqual(parseCatalog("{bad", "5"), DEFAULT_CATALOG);
  assert.deepEqual(parseCatalog(JSON.stringify({ freePlanId: "x", plans: [{ id: "free", quota: 5 }] }), "5"), DEFAULT_CATALOG);
  assert.deepEqual(parseCatalog(JSON.stringify({ freePlanId: "free", plans: [{ id: "free", quota: -1 }] }), "5"), DEFAULT_CATALOG);
  assert.equal(parseCatalog(JSON.stringify({ freePlanId: "free", plans: [{ id: "free", quota: 5 }] }), "0").rewardScrolls, 10);
});
