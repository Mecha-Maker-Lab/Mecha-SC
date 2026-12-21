// مفتاح اختبار حتمي مشتق من نص ثابت (ليس سرًا ولا يُستخدم في الإنتاج).
import { createHash } from "node:crypto";
import { loadPrivateKey } from "../../src/envelope";

export const testKey = () => loadPrivateKey(createHash("sha256").update("super-controller-test-vector").digest().toString("base64"));
