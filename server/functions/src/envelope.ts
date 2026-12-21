// الغلاف الموقَّع: الحمولة JSON بترميز base64url بلا حشو، والتوقيع Ed25519 على بايتات الحمولة نفسها.
// يطابق SignatureVerifier في التطبيق (core/data).
import { createPrivateKey, createPublicKey, KeyObject, sign } from "node:crypto";

export interface Envelope {
  payload: string;
  sig: string;
}

/** بادئة PKCS#8 لمفتاح Ed25519 خام (32 بايت). */
const PKCS8_PREFIX = Buffer.from("302e020100300506032b657004220420", "hex");

/** يقبل البذرة الخام (32 بايت بترميز base64) أو PEM بصيغة PKCS#8. */
export function loadPrivateKey(secret: string): KeyObject {
  const trimmed = secret.trim();
  if (trimmed.startsWith("-----BEGIN")) return createPrivateKey(trimmed);
  const seed = Buffer.from(trimmed, "base64");
  if (seed.length !== 32) throw new Error("signing key must be 32 bytes");
  return createPrivateKey({ key: Buffer.concat([PKCS8_PREFIX, seed]), format: "der", type: "pkcs8" });
}

/** المفتاح العام الخام (32 بايت) بترميز base64، كما يضعه التطبيق في SC_ENTITLEMENT_PUBLIC_KEY. */
export function publicKeyBase64(key: KeyObject): string {
  const spki = createPublicKey(key).export({ format: "der", type: "spki" });
  return Buffer.from(spki.subarray(spki.length - 32)).toString("base64");
}

export function signEnvelope(key: KeyObject, body: Record<string, unknown>): Envelope {
  const bytes = Buffer.from(JSON.stringify(body), "utf8");
  return { payload: bytes.toString("base64url"), sig: sign(null, bytes, key).toString("base64url") };
}
