// توليد مفتاح توقيع جديد: يكتب البذرة الخاصة في ملف (لـ Secret Manager) ويطبع المفتاح العام فقط.
// لا يُطبع المفتاح الخاص أبدًا، والملف محذوف من git عبر .gitignore.
import { generateKeyPairSync } from "node:crypto";
import { writeFileSync } from "node:fs";
import { publicKeyBase64 } from "../envelope";

const out = process.argv[2] ?? "signing-key.local";
const { privateKey } = generateKeyPairSync("ed25519");
const der = privateKey.export({ format: "der", type: "pkcs8" });
writeFileSync(out, Buffer.from(der.subarray(der.length - 32)).toString("base64"), { mode: 0o600 });
console.log(`Private seed written to ${out} (do not commit, do not share).`);
console.log(`Public key for the app (GitHub secret SC_ENTITLEMENT_PUBLIC_KEY):\n${publicKeyBase64(privateKey)}`);
