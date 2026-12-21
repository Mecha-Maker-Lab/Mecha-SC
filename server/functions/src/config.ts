// إعدادات الخادم: القيم الثابتة هنا، وقيم قابلة للتعديل من مستند Firestore ‏config/app دون نشر جديد.

/** أقرب منطقة مدعومة للسعودية: الدمام (me-central2)، للجيل الثاني فقط. */
export const REGION = "me-central2";

/** اسم حزمة نسخة المتجر (نسخة المالك لا تتصل بالخادم). */
export const PACKAGE_NAME = "com.mmlab.supercontroller";

export type Tier = "NONE" | "BASIC" | "ADVANCED" | "PRO";

/** الاشتراكات ومستوياتها (ترتيبها = قوتها). */
export const SUBSCRIPTIONS: Record<string, Tier> = {
  sc_basic: "BASIC",
  sc_advanced: "ADVANCED",
  sc_pro: "PRO",
};

/** حزم الرموز (مستهلكة) وعدد رموز كل حزمة. */
export const TOKEN_PACKS: Record<string, number> = {
  sc_tokens_500: 500,
  sc_tokens_2000: 2000,
  sc_tokens_10000: 10000,
};

/** المكافآت كما يرسلها التطبيق في customData. */
export type RewardKind = "AD_FREE_HOUR" | "TOKENS_30" | "AUTOMATION_SLOT";
export const REWARD_KINDS: readonly RewardKind[] = ["AD_FREE_HOUR", "TOKENS_30", "AUTOMATION_SLOT"];

/** القيم القابلة للتعديل (الإعداد البعيد الموقَّع). */
export interface AppConfig {
  dailyFreeTokens: number;
  rewardTokens: number;
  adFreeMinutes: number;
  maxExtraSlots: number;
  maxRewardsPerDay: number;
  advancedMonthlyTokens: number;
  proDailyCap: number;
  leaseHours: number;
  leaseMaxFromBalance: number;
  requestsPerMinute: number;
}

export const DEFAULT_CONFIG: AppConfig = {
  dailyFreeTokens: 20,
  rewardTokens: 30,
  adFreeMinutes: 60,
  maxExtraSlots: 5,
  maxRewardsPerDay: 10,
  advancedMonthlyTokens: 1000,
  proDailyCap: 2000,
  leaseHours: 24,
  leaseMaxFromBalance: 1000,
  requestsPerMinute: 60,
};

/** دمج القيم المخزنة مع الافتراضية، مع رفض أي قيمة ليست عددًا صحيحًا موجبًا. */
export function mergeConfig(stored: Record<string, unknown> | undefined): AppConfig {
  const out: AppConfig = { ...DEFAULT_CONFIG };
  if (!stored) return out;
  for (const key of Object.keys(DEFAULT_CONFIG) as (keyof AppConfig)[]) {
    const v = stored[key];
    if (typeof v === "number" && Number.isInteger(v) && v >= 0) out[key] = v;
  }
  return out;
}

export const DAY_MS = 24 * 60 * 60 * 1000;
export const MONTH_MS = 30 * DAY_MS;
