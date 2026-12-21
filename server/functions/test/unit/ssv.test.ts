// تحقق AdMob SSV بمفتاح P-256 مولَّد للاختبار.
import { test } from "node:test";
import assert from "node:assert/strict";
import { generateKeyPairSync, sign } from "node:crypto";
import { verifySsv } from "../../src/ssv";

const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "prime256v1" });
const keys = async () => new Map([["42", publicKey.export({ format: "pem", type: "spki" }).toString()]]);
const signed = (query: string, keyId = "42") => {
  const sig = sign("sha256", Buffer.from(query), { key: privateKey, dsaEncoding: "der" }).toString("base64url");
  return `${query}&signature=${sig}&key_id=${keyId}`;
};
const Q = "ad_network=5450213213286189855&ad_unit=1234&custom_data=TOKENS_30&reward_amount=1&reward_item=t&timestamp=1766311200000&transaction_id=tx1&user_id=install-1";

test("valid callback yields the reward", async () => {
  assert.deepEqual(await verifySsv(signed(Q), keys), { transactionId: "tx1", userId: "install-1", customData: "TOKENS_30", timestamp: 1766311200000 });
});

test("altered fields, unknown key or missing signature are refused", async () => {
  const s = signed(Q);
  assert.equal(await verifySsv(s.replace("TOKENS_30", "AD_FREE_HOUR"), keys), null);
  assert.equal(await verifySsv(signed(Q, "7"), keys), null);
  assert.equal(await verifySsv(Q, keys), null);
});
