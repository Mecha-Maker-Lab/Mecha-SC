// قواعد الرموز والإيجار والمكافآت.
import { test } from "node:test";
import assert from "node:assert/strict";
import { DAY_MS, DEFAULT_CONFIG as cfg, mergeConfig, MONTH_MS } from "../../src/config";
import { applyReward, canSpend, closeLease, EMPTY_USER, entitlementBody, issueLease, refresh, UserState } from "../../src/ledger";

const NOW = Date.UTC(2026, 11, 21, 10);
const user = (p: Partial<UserState> = {}): UserState => ({ ...EMPTY_USER, ...p });

test("daily bonus is 20 free and doubled for subscribers, once a day", () => {
  assert.equal(refresh(user(), NOW, cfg).bonusLeft, 20);
  assert.equal(refresh(user({ tier: "BASIC", tierExpiresAt: NOW + DAY_MS }), NOW, cfg).bonusLeft, 40);
  const used = { ...refresh(user(), NOW, cfg), bonusLeft: 3 };
  assert.equal(refresh(used, NOW + 1000, cfg).bonusLeft, 3);
  assert.equal(refresh(used, NOW + DAY_MS, cfg).bonusLeft, 20);
});

test("expired subscription falls back to free", () => {
  assert.equal(refresh(user({ tier: "BASIC", tierExpiresAt: NOW - 1 }), NOW, cfg).bonusLeft, 20);
  assert.equal(entitlementBody(user({ tier: "PRO", tierExpiresAt: NOW - 1 }), "i", NOW).tier, "NONE");
});

test("advanced gets 1000 tokens monthly", () => {
  const adv = user({ tier: "ADVANCED", tierExpiresAt: NOW + MONTH_MS * 2 });
  const once = refresh(adv, NOW, cfg);
  assert.equal(once.balance, 1000);
  assert.equal(refresh({ ...once, bonusDay: "" }, NOW + DAY_MS, cfg).balance, 1000);
  assert.equal(refresh(once, NOW + MONTH_MS, cfg).balance, 2000);
});

test("lease takes bonus first then capped balance, and refunds what was not spent", () => {
  const u = refresh(user({ balance: 5000 }), NOW, cfg);
  const { user: after, lease } = issueLease(u, "u", "i", NOW, cfg);
  assert.equal(lease.allowance, 20 + 1000);
  assert.equal(after.balance, 4000);
  assert.equal(after.bonusLeft, 0);
  const back = closeLease(after, { ...lease, accepted: 25 });
  assert.equal(back.bonusLeft, 0);
  assert.equal(back.balance, 4000 + 995);
});

test("unspent bonus from an earlier day is not refunded", () => {
  const u = refresh(user(), NOW, cfg);
  const { user: after, lease } = issueLease(u, "u", "i", NOW, cfg);
  const tomorrow = refresh(after, NOW + DAY_MS, cfg);
  assert.equal(closeLease(tomorrow, lease).bonusLeft, 20);
});

test("lease allowance is enforced; pro is unlimited up to the daily cap", () => {
  const { lease } = issueLease(refresh(user(), NOW, cfg), "u", "i", NOW, cfg);
  assert.ok(canSpend({ ...lease, accepted: 19 }, 0));
  assert.equal(canSpend({ ...lease, accepted: 20 }, 0), false);
  const pro = issueLease(user({ tier: "PRO", tierExpiresAt: NOW + DAY_MS * 3 }), "u", "i", NOW, cfg).lease;
  assert.ok(pro.unlimited);
  assert.ok(canSpend(pro, 1999));
  assert.equal(canSpend(pro, 2000), false);
});

test("pro lease never outlives the subscription", () => {
  const pro = issueLease(user({ tier: "PRO", tierExpiresAt: NOW + 1000 }), "u", "i", NOW, cfg).lease;
  assert.equal(pro.expiresAt, NOW + 1000);
});

test("rewards: ad-free hour stacks, tokens, slots capped, daily limit", () => {
  const a = applyReward(user(), "AD_FREE_HOUR", NOW, cfg)!;
  assert.equal(a.adFreeUntil, NOW + 3600_000);
  assert.equal(applyReward(a, "AD_FREE_HOUR", NOW, cfg)!.adFreeUntil, NOW + 7200_000);
  assert.equal(applyReward(user(), "TOKENS_30", NOW, cfg)!.balance, 30);
  assert.equal(applyReward(user({ extraSlots: 5 }), "AUTOMATION_SLOT", NOW, cfg), null);
  assert.equal(applyReward(user(), "UNKNOWN", NOW, cfg), null);
  let u = user();
  for (let i = 0; i < 10; i++) u = applyReward(u, "TOKENS_30", NOW, cfg)!;
  assert.equal(applyReward(u, "TOKENS_30", NOW, cfg), null);
  assert.ok(applyReward(u, "TOKENS_30", NOW + DAY_MS, cfg));
});

test("entitlement shows bonus plus balance and free expires in a day", () => {
  const body = entitlementBody(user({ balance: 7, bonusLeft: 20 }), "i", NOW);
  assert.deepEqual(body, { kind: "entitlement", installId: "i", tier: "NONE", expiresAt: NOW + DAY_MS, adFreeUntil: 0, extraSlots: 0, balance: 27 });
});

test("remote config keeps only known numeric keys", () => {
  const merged = mergeConfig({ dailyFreeTokens: 25, evil: "x", rewardTokens: "nope" });
  assert.equal(merged.dailyFreeTokens, 25);
  assert.equal(merged.rewardTokens, 30);
  assert.equal((merged as unknown as Record<string, unknown>).evil, undefined);
});
