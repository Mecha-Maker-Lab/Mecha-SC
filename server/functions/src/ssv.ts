// تحقق AdMob من جهة الخادم (SSV): توقيع ECDSA على نص الاستعلام قبل معامل signature.
import { verify } from "node:crypto";

export const VERIFIER_KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";

export interface SsvReward {
  transactionId: string;
  userId: string;
  customData: string;
  timestamp: number;
}

/** مصدر المفاتيح العامة (keyId ⇒ PEM)، يُخزَّن مؤقتًا ويُستبدل في الاختبارات. */
export type KeySource = () => Promise<Map<string, string>>;

let cache: { at: number; keys: Map<string, string> } | null = null;
const CACHE_MS = 6 * 60 * 60 * 1000;

export const googleKeys: KeySource = async () => {
  if (cache && Date.now() - cache.at < CACHE_MS) return cache.keys;
  const res = await fetch(VERIFIER_KEYS_URL);
  if (!res.ok) throw new Error("ssv keys unavailable");
  const body = (await res.json()) as { keys: { keyId: number | string; pem: string }[] };
  const keys = new Map(body.keys.map((k) => [String(k.keyId), k.pem]));
  cache = { at: Date.now(), keys };
  return keys;
};

/**
 * يتحقق من رابط الاستدعاء كما أرسله AdMob. [rawQuery] نص الاستعلام بعد «?» كما هو (بلا فك ترميز).
 * يعيد بيانات المكافأة أو null إن كان التوقيع غير صالح.
 */
export async function verifySsv(rawQuery: string, keys: KeySource): Promise<SsvReward | null> {
  const at = rawQuery.indexOf("&signature=");
  if (at <= 0) return null;
  const message = rawQuery.slice(0, at);
  const params = new URLSearchParams(rawQuery);
  const signature = params.get("signature");
  const keyId = params.get("key_id");
  if (!signature || !keyId) return null;
  const pem = (await keys()).get(keyId);
  if (!pem) return null;
  const ok = verify("sha256", Buffer.from(message, "utf8"), { key: pem, dsaEncoding: "der" }, Buffer.from(signature, "base64url"));
  if (!ok) return null;
  const transactionId = params.get("transaction_id") ?? "";
  const userId = params.get("user_id") ?? "";
  if (!transactionId || !userId) return null;
  return { transactionId, userId, customData: params.get("custom_data") ?? "", timestamp: Number(params.get("timestamp") ?? 0) };
}
