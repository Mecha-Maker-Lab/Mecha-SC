// منطق الرصيد على الخادم (مصدر الحقيقة). دوال نقية قابلة للاختبار؛ index.ts يغلّفها بمعاملات Firestore.
import { Catalog, Plan, ResetPeriod, planById } from "./plans";

export interface Account {
  planId: string;
  remaining: number;
  unlimited: boolean;
  quota: number;
  periodStart: number; // ms UTC
  nextReset: number; // ms UTC
  recentOps: string[]; // آخر العمليات المطبقة لمنع التكرار
  subscription?: { productId: string; purchaseToken: string; expiry: number } | null;
}

export interface Op {
  id: string;
  at: number;
}

export const MAX_RECENT_OPS = 500;
export const MAX_OPS_PER_CALL = 500;

function advance(ms: number, period: ResetPeriod): number {
  const d = new Date(ms);
  if (period === "WEEKLY") d.setUTCDate(d.getUTCDate() + 7);
  else d.setUTCMonth(d.getUTCMonth() + 1);
  return d.getTime();
}

/** بداية الفترة التي تحتوي now، وموعد التجديد التالي (نفس QuotaReset.kt). */
export function periodAt(periodStart: number, period: ResetPeriod, now: number): { start: number; next: number } {
  let start = periodStart;
  let next = advance(start, period);
  while (next <= now) {
    start = next;
    next = advance(start, period);
  }
  return { start, next };
}

/** حساب جديد أو خطة جديدة: رصيد كامل وفترة تبدأ الآن. */
export function freshAccount(plan: Plan, now: number, subscription: Account["subscription"] = null): Account {
  return {
    planId: plan.id,
    remaining: plan.quota ?? 0,
    unlimited: plan.quota === null,
    quota: plan.quota ?? 0,
    periodStart: now,
    nextReset: advance(now, plan.period),
    recentOps: [],
    subscription,
  };
}

/**
 * يطبّق ما يلزم قبل أي عملية: انتهاء الاشتراك (العودة للمجانية)، تغيّر حصة الخطة في Remote Config،
 * وتجديد الرصيد إن حان موعده (المكافآت غير المستخدمة لا تُرحَّل).
 */
export function normalize(acc: Account, catalog: Catalog, now: number): Account {
  if (acc.subscription && acc.subscription.expiry <= now) {
    return { ...freshAccount(planById(catalog, catalog.freePlanId), now), recentOps: acc.recentOps };
  }
  const plan = planById(catalog, acc.planId);
  let next: Account = { ...acc, planId: plan.id, unlimited: plan.quota === null, quota: plan.quota ?? 0 };
  if (now >= acc.nextReset) {
    const p = periodAt(acc.periodStart, plan.period, now);
    next = { ...next, remaining: plan.quota ?? 0, periodStart: p.start, nextReset: p.next };
  }
  return next;
}

/**
 * يطبّق عمليات الاستهلاك القادمة من الهاتف (التالي/السابق، وحدة لكل ضغطة).
 * - عملية مكررة (موجودة في recentOps) تُقرّ ولا تُخصم مرة ثانية.
 * - عملية من فترة سابقة (قبل آخر تجديد) تُقرّ ولا تُخصم.
 * - الرصيد لا ينزل تحت الصفر أبدًا: العمليات الزائدة تُقرّ وتُهمل (الهاتف لا يقلّب حين يصل للصفر محليًا،
 *   لكن قد يحدث ذلك عند الاستخدام دون اتصال على جهازين).
 */
export function applyOps(acc: Account, ops: Op[], now: number): { account: Account; acknowledged: string[] } {
  const seen = new Set(acc.recentOps);
  const applied: string[] = [];
  const acknowledged: string[] = [];
  let remaining = acc.remaining;
  const sorted = [...ops].sort((a, b) => a.at - b.at);
  for (const op of sorted) {
    if (typeof op?.id !== "string" || op.id.length === 0 || op.id.length > 64) continue;
    acknowledged.push(op.id);
    if (seen.has(op.id)) continue;
    seen.add(op.id);
    applied.push(op.id);
    const at = Number.isFinite(op.at) ? Math.min(op.at, now) : now;
    if (acc.unlimited || at < acc.periodStart) continue;
    remaining = Math.max(0, remaining - 1);
  }
  const recentOps = [...acc.recentOps, ...applied].slice(-MAX_RECENT_OPS);
  return { account: { ...acc, remaining, recentOps }, acknowledged };
}

/** مكافأة إعلان: تضاف فوق الرصيد الحالي (بلا حد يومي). لا معنى لها في خطة بلا حد. */
export function grantReward(acc: Account, amount: number): Account {
  if (acc.unlimited) return acc;
  return { ...acc, remaining: acc.remaining + amount };
}

/** ما يُرسل للهاتف (نفس شكل المستند، بلا بيانات الشراء). */
export function publicView(acc: Account): Omit<Account, "subscription"> {
  const { subscription: _ignored, ...rest } = acc;
  return rest;
}
