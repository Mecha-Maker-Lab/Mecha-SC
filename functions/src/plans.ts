// الخطط من Remote Config: نفس الشكل والتحقق الموجودين في التطبيق (RemoteConfigParser.kt)
export type ResetPeriod = "WEEKLY" | "MONTHLY";

export interface Plan {
  id: string;
  quota: number | null; // null = بلا حد
  period: ResetPeriod;
  productId: string | null; // null = الخطة المجانية
}

export interface Catalog {
  freePlanId: string;
  plans: Plan[];
  rewardScrolls: number;
}

export const KEY_PLANS = "oztok_plans";
export const KEY_REWARD_SCROLLS = "oztok_reward_scrolls";

export const DEFAULT_CATALOG: Catalog = {
  freePlanId: "free",
  plans: [{ id: "free", quota: 50, period: "WEEKLY", productId: null }],
  rewardScrolls: 10,
};

/** أي قيمة غير صالحة ⇒ نرجع الاحتياطي بدل كسر الخادم. */
export function parseCatalog(plansJson: string | undefined, rewardScrolls: string | undefined, fallback: Catalog = DEFAULT_CATALOG): Catalog {
  let raw: unknown;
  try {
    raw = JSON.parse(plansJson ?? "");
  } catch {
    return fallback;
  }
  const obj = raw as { freePlanId?: unknown; plans?: unknown };
  if (typeof obj?.freePlanId !== "string" || !Array.isArray(obj.plans) || obj.plans.length === 0) return fallback;
  const plans: Plan[] = [];
  for (const p of obj.plans as Record<string, unknown>[]) {
    if (typeof p?.id !== "string") return fallback;
    const quota = p.quota === undefined || p.quota === null ? null : p.quota;
    if (quota !== null && (typeof quota !== "number" || !Number.isInteger(quota) || quota < 0)) return fallback;
    const period = p.period === undefined ? "MONTHLY" : p.period;
    if (period !== "WEEKLY" && period !== "MONTHLY") return fallback;
    const productId = typeof p.productId === "string" ? p.productId : null;
    plans.push({ id: p.id, quota: quota as number | null, period, productId });
  }
  if (new Set(plans.map((p) => p.id)).size !== plans.length) return fallback;
  if (!plans.some((p) => p.id === obj.freePlanId && p.productId === null)) return fallback;
  const reward = Number(rewardScrolls);
  return {
    freePlanId: obj.freePlanId,
    plans,
    rewardScrolls: Number.isInteger(reward) && reward > 0 ? reward : fallback.rewardScrolls,
  };
}

export function planById(c: Catalog, id: string | undefined): Plan {
  return c.plans.find((p) => p.id === id) ?? c.plans.find((p) => p.id === c.freePlanId)!;
}

export function planForProduct(c: Catalog, productId: string): Plan | undefined {
  return c.plans.find((p) => p.productId === productId);
}
