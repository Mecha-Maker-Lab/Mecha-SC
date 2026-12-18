import { test } from "node:test";
import assert from "node:assert/strict";
import { generateKeyPairSync, sign } from "node:crypto";
import { parseSsvQuery, verifySignature } from "../src/ssv";

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "prime256v1" });
const pem = publicKey.export({ type: "spki", format: "pem" }).toString();

function signed(message: string): string {
  const sig = sign("sha256", Buffer.from(message), { key: privateKey, dsaEncoding: "der" }).toString("base64url");
  return `${message}&signature=${sig}&key_id=123`;
}

test("valid signature passes", () => {
  const q = signed("ad_network=1&ad_unit=2&reward_amount=1&reward_item=s&timestamp=1&transaction_id=tx1&user_id=u1");
  const p = parseSsvQuery(q)!;
  assert.equal(p.userId, "u1");
  assert.equal(p.transactionId, "tx1");
  assert.equal(p.keyId, "123");
  assert.ok(verifySignature(p.message, p.signature, pem));
});

test("tampered message fails", () => {
  const q = signed("transaction_id=tx1&user_id=u1").replace("user_id=u1", "user_id=attacker");
  const p = parseSsvQuery(q)!;
  assert.equal(verifySignature(p.message, p.signature, pem), false);
});

test("missing fields are rejected", () => {
  assert.equal(parseSsvQuery("transaction_id=tx1&user_id=u1"), null);
  assert.equal(parseSsvQuery(signed("transaction_id=tx1")), null);
});
