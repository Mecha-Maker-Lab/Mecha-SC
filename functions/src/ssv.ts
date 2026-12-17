// التحقق من توقيع AdMob Server-Side Verification (ECDSA SHA-256 بمفاتيح Google العامة).
import { createPublicKey, verify } from "node:crypto";

export const VERIFIER_KEYS_URL = "https://www.gstatic.com/admob/reward/verifier-keys.json";

export interface VerifierKey {
  keyId: number;
  pem: string;
}

export interface SsvParams {
  message: string;
  signature: string;
  keyId: string;
  transactionId: string;
  userId: string;
}

/**
 * يفصل الاستعلام كما تنص AdMob: الرسالة الموقعة هي كل ما قبل "&signature=" بالترتيب الأصلي،
 * وsignature وkey_id هما آخر معاملين.
 */
export function parseSsvQuery(rawQuery: string): SsvParams | null {
  const idx = rawQuery.indexOf("&signature=");
  if (idx <= 0) return null;
  const message = rawQuery.substring(0, idx);
  const tail = new URLSearchParams(rawQuery.substring(idx + 1));
  const all = new URLSearchParams(message);
  const signature = tail.get("signature");
  const keyId = tail.get("key_id");
  const transactionId = all.get("transaction_id");
  const userId = all.get("user_id");
  if (!signature || !keyId || !transactionId || !userId) return null;
  return { message, signature, keyId, transactionId, userId };
}

export function verifySignature(message: string, signatureB64Url: string, pem: string): boolean {
  try {
    const key = createPublicKey(pem);
    const sig = Buffer.from(signatureB64Url, "base64url");
    return verify("sha256", Buffer.from(message, "utf8"), { key, dsaEncoding: "der" }, sig);
  } catch {
    return false;
  }
}

let cache: { at: number; keys: VerifierKey[] } | null = null;

/** مفاتيح Google تُخزَّن ساعة في الذاكرة. */
export async function fetchVerifierKeys(now: number = Date.now()): Promise<VerifierKey[]> {
  if (cache && now - cache.at < 3_600_000) return cache.keys;
  const res = await fetch(VERIFIER_KEYS_URL);
  if (!res.ok) throw new Error(`verifier keys http ${res.status}`);
  const body = (await res.json()) as { keys: { keyId: number; pem: string }[] };
  cache = { at: now, keys: body.keys.map((k) => ({ keyId: k.keyId, pem: k.pem })) };
  return cache.keys;
}
