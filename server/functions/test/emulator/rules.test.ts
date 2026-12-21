// قواعد Firestore: كل وصول مباشر من العملاء مرفوض (الخادم وحده يكتب عبر Admin SDK).
import { after, before, test } from "node:test";
import { readFileSync } from "node:fs";
import { assertFails, initializeTestEnvironment, RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";

let env: RulesTestEnvironment;
before(async () => {
  env = await initializeTestEnvironment({ projectId: "demo-super-controller", firestore: { rules: readFileSync("../firestore.rules", "utf8") } });
});
after(async () => env?.cleanup());

test("signed-in and anonymous clients can neither read nor write", async () => {
  for (const ctx of [env.authenticatedContext("u1"), env.unauthenticatedContext()]) {
    const db = ctx.firestore();
    await assertFails(getDoc(doc(db, "users/u1")));
    await assertFails(setDoc(doc(db, "users/u1"), { balance: 1e9 }));
    await assertFails(getDoc(doc(db, "config/app")));
  }
});
