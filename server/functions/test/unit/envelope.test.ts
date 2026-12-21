// الغلاف: توقيع يتحقق منه أي منفّذ Ed25519 بالصيغة نفسها التي يقرؤها التطبيق.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createPublicKey, generateKeyPairSync, verify } from "node:crypto";
import { loadPrivateKey, publicKeyBase64, signEnvelope } from "../../src/envelope";
import { testKey } from "./vector";

const rawPublic = (b64: string) =>
  createPublicKey({ key: Buffer.concat([Buffer.from("302a300506032b6570032100", "hex"), Buffer.from(b64, "base64")]), format: "der", type: "spki" });

test("envelope verifies with the raw 32-byte public key", () => {
  const key = testKey();
  const pub = publicKeyBase64(key);
  assert.equal(Buffer.from(pub, "base64").length, 32);
  const env = signEnvelope(key, { kind: "entitlement", installId: "i1", balance: 5 });
  assert.doesNotMatch(env.payload + env.sig, /[=+/]/);
  const bytes = Buffer.from(env.payload, "base64url");
  assert.ok(verify(null, bytes, rawPublic(pub), Buffer.from(env.sig, "base64url")));
  assert.equal(JSON.parse(bytes.toString("utf8")).kind, "entitlement");
});

test("tampered payload fails", () => {
  const key = testKey();
  const env = signEnvelope(key, { kind: "lease", allowance: 10 });
  const forged = Buffer.from(JSON.stringify({ kind: "lease", allowance: 9999 }));
  assert.equal(verify(null, forged, rawPublic(publicKeyBase64(key)), Buffer.from(env.sig, "base64url")), false);
});

test("PEM keys load too, and wrong sizes are refused", () => {
  const pem = generateKeyPairSync("ed25519").privateKey.export({ format: "pem", type: "pkcs8" }).toString();
  assert.equal(loadPrivateKey(pem).asymmetricKeyType, "ed25519");
  assert.throws(() => loadPrivateKey(Buffer.alloc(16).toString("base64")));
});

test("fixed vector matches the app test (SignatureVerifierTest)", () => {
  // الحمولة والتوقيع نفسهما مُثبتان في اختبار التطبيق؛ Ed25519 حتمي فأي اختلاف يعني تغيّر الصيغة
  const env = signEnvelope(testKey(), { kind: "entitlement", installId: "vector", tier: "PRO", expiresAt: 1, adFreeUntil: 0, extraSlots: 0, balance: 7 });
  assert.deepEqual({ pub: publicKeyBase64(testKey()), ...env }, VECTOR);
});

export const VECTOR = {
  pub: "YYtoIcs5WECnPT+dhBLFOEvwXHkUCRKhfXag9ZEX98U=",
  payload: "eyJraW5kIjoiZW50aXRsZW1lbnQiLCJpbnN0YWxsSWQiOiJ2ZWN0b3IiLCJ0aWVyIjoiUFJPIiwiZXhwaXJlc0F0IjoxLCJhZEZyZWVVbnRpbCI6MCwiZXh0cmFTbG90cyI6MCwiYmFsYW5jZSI6N30",
  sig: "8qEiAxYCeM04llA1jP_C_syln4d4N8K0oObvbDNBz8ArDq0GeNMvysLJAOQ6TA2lSTbluka8qF7fs2ECmE0ABA",
};
