// قواعد الرموز والإيجار (منطق خالص بلا قاعدة بيانات، يُختبر وحده).
import { AppConfig, DAY_MS, MONTH_MS, Tier } from "./config";

/** حالة المستخدم كما تُحفظ في users/{uid}. */
export interface UserState {
  balance: number;
  tier: Tier;
  tierExpiresAt: number;
  adFreeUntil: number;
  extraSlots: number;
  bonusDay: string;
  bonusLeft: number;
  monthlyGrantAt: number;
  rewardsDay: string;
  rewardsToday: number;
  /** بصمة رمز الاشتراك الحالي (لا الرمز نفسه). */
  subscriptionToken?: string;
}

export const EMPTY_USER: UserState = {
  balance: 0,
  tier: "NONE",
  tierExpiresAt: 0,
  adFreeUntil: 0,
  extraSlots: 0,
  bonusDay: "",
  bonusLeft: 0,
  monthlyGrantAt: 0,
  rewardsDay: "",
  rewardsToday: 0,
};

/** يوم UTC بصيغة YYYY-MM-DD. */
export const utcDay = (now: number): string => new Date(now).toISOString().slice(0, 10);

/** المستوى الفعّال الآن (المنتهي = NONE). */
export function effectiveTier(u: UserState, now: number): Tier {
  return u.tier !== "NONE" && now < u.tierExpiresAt ? u.tier : "NONE";
}

/** المنحة اليومية: 20 مجانًا، ومضاعفة لأي اشتراك. */
export function dailyGrant(tier: Tier, cfg: AppConfig): number {
  return tier === "NONE" ? cfg.dailyFreeTokens : cfg.dailyFreeTokens * 2;
}

/** تجديد المنحة اليومية ومنحة Advanced الشهرية عند أول طلب في اليوم. */
export function refresh(u: UserState, now: number, cfg: AppConfig): UserState {
  const tier = effectiveTier(u, now);
  let next = { ...u };
  const today = utcDay(now);
  if (next.bonusDay !== today) next = { ...next, bonusDay: today, bonusLeft: dailyGrant(tier, cfg) };
  if (tier === "ADVANCED" && now - next.monthlyGrantAt >= MONTH_MS) {
    next = { ...next, balance: next.balance + cfg.advancedMonthlyTokens, monthlyGrantAt: now };
  }
  return next;
}

/** إيجار جديد كما يُحفظ في leases/{leaseId}. */
export interface LeaseRecord {
  uid: string;
  installId: string;
  allowance: number;
  fromBonus: number;
  fromBalance: number;
  bonusDay: string;
  issuedAt: number;
  expiresAt: number;
  unlimited: boolean;
  dailyCap: number;
  accepted: number;
  closed: boolean;
}

/**
 * حجز إيجار: المنحة اليومية أولًا ثم الرصيد (بحد أقصى). Pro: بلا حد مع حد يومي عادل.
 * يعيد المستخدم بعد الحجز والإيجار.
 */
export function issueLease(u: UserState, uid: string, installId: string, now: number, cfg: AppConfig): { user: UserState; lease: LeaseRecord } {
  const tier = effectiveTier(u, now);
  const base = { uid, installId, issuedAt: now, accepted: 0, closed: false, bonusDay: u.bonusDay };
  let expiresAt = now + cfg.leaseHours * 60 * 60 * 1000;
  if (tier === "PRO") {
    expiresAt = Math.min(expiresAt, u.tierExpiresAt);
    return { user: u, lease: { ...base, allowance: 0, fromBonus: 0, fromBalance: 0, expiresAt, unlimited: true, dailyCap: cfg.proDailyCap } };
  }
  const fromBonus = Math.max(0, u.bonusLeft);
  const fromBalance = Math.min(Math.max(0, u.balance), cfg.leaseMaxFromBalance);
  return {
    user: { ...u, bonusLeft: 0, balance: u.balance - fromBalance },
    lease: { ...base, allowance: fromBonus + fromBalance, fromBonus, fromBalance, expiresAt, unlimited: false, dailyCap: 0 },
  };
}

/** إغلاق إيجار قديم: يُعاد غير المصروف (الرصيد دائمًا، والمنحة إن كانت من اليوم نفسه). الصرف يأخذ من المنحة أولًا. */
export function closeLease(u: UserState, l: LeaseRecord): UserState {
  if (l.closed || l.unlimited) return u;
  const spentFromBonus = Math.min(l.accepted, l.fromBonus);
  const spentFromBalance = Math.max(0, l.accepted - l.fromBonus);
  const refundBalance = Math.max(0, l.fromBalance - spentFromBalance);
  const refundBonus = l.bonusDay === u.bonusDay ? Math.max(0, l.fromBonus - spentFromBonus) : 0;
  return { ...u, balance: u.balance + refundBalance, bonusLeft: u.bonusLeft + refundBonus };
}

/** هل يُقبل صرف جديد على هذا الإيجار؟ [todayCount] لعدّ الحد اليومي في Pro. */
export function canSpend(l: LeaseRecord, todayCount: number): boolean {
  if (l.unlimited) return l.dailyCap <= 0 || todayCount < l.dailyCap;
  return l.accepted < l.allowance;
}

/** مكافأة إعلان بعد تحقق AdMob: تعيد المستخدم الجديد أو null إن تجاوز الحد اليومي. */
export function applyReward(u: UserState, reward: string, now: number, cfg: AppConfig): UserState | null {
  const today = utcDay(now);
  const count = u.rewardsDay === today ? u.rewardsToday : 0;
  if (count >= cfg.maxRewardsPerDay) return null;
  const counted = { ...u, rewardsDay: today, rewardsToday: count + 1 };
  switch (reward) {
    case "AD_FREE_HOUR":
      return { ...counted, adFreeUntil: Math.max(now, u.adFreeUntil) + cfg.adFreeMinutes * 60 * 1000 };
    case "TOKENS_30":
      return { ...counted, balance: u.balance + cfg.rewardTokens };
    case "AUTOMATION_SLOT":
      return u.extraSlots >= cfg.maxExtraSlots ? null : { ...counted, extraSlots: u.extraSlots + 1 };
    default:
      return null;
  }
}

/** حمولة الاستحقاق الموقَّعة (تطابق EntitlementPayload في التطبيق). */
export function entitlementBody(u: UserState, installId: string, now: number) {
  const tier = effectiveTier(u, now);
  return {
    kind: "entitlement",
    installId,
    tier,
    // الاستحقاق المجاني يُعاد طلبه بعد يوم؛ الاشتراك حتى انتهائه
    expiresAt: tier === "NONE" ? now + DAY_MS : u.tierExpiresAt,
    adFreeUntil: u.adFreeUntil,
    extraSlots: u.extraSlots,
    balance: Math.max(0, u.balance) + Math.max(0, u.bonusLeft),
  };
}

/** حمولة الإيجار الموقَّعة (تطابق LeasePayload في التطبيق). */
export function leaseBody(leaseId: string, l: LeaseRecord) {
  return {
    kind: "lease",
    leaseId,
    installId: l.installId,
    allowance: l.allowance,
    issuedAt: l.issuedAt,
    expiresAt: l.expiresAt,
    unlimited: l.unlimited,
    dailyCap: l.dailyCap,
  };
}
