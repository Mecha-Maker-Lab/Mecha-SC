// OzTok Cloud Functions: الخادم مصدر الحقيقة للرصيد. العميل لا يكتب في Firestore أبدًا (انظر firestore.rules).
import { createHash } from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getFirestore, Transaction } from "firebase-admin/firestore";
import { getRemoteConfig } from "firebase-admin/remote-config";
import { logger } from "firebase-functions";
import { HttpsError, onCall, onRequest, CallableRequest } from "firebase-functions/v2/https";
import { setGlobalOptions } from "firebase-functions/v2";
import { androidpublisher, auth as googleAuth } from "@googleapis/androidpublisher";
import { Account, MAX_OPS_PER_CALL, Op, applyOps, freshAccount, grantReward, normalize, publicView } from "./ledger";
import { Catalog, DEFAULT_CATALOG, KEY_PLANS, KEY_REWARD_SCROLLS, parseCatalog, planById, planForProduct } from "./plans";
import { fetchVerifierKeys, parseSsvQuery, verifySignature } from "./ssv";

initializeApp();
setGlobalOptions({ region: "europe-west1", maxInstances: 20 });

const db = getFirestore();
const PACKAGE_NAME = "com.mmlab.oztok";

// ---- Remote Config (نفس المفاتيح التي يقرؤها التطبيق) مع ذاكرة مؤقتة 5 دقائق ----
let catalogCache: { at: number; catalog: Catalog } | null = null;

async function catalog(): Promise<Catalog> {
  const now = Date.now();
  if (catalogCache && now - catalogCache.at < 300_000) return catalogCache.catalog;
  try {
    const template = await getRemoteConfig().getTemplate();
    const value = (key: string) => {
      const dv = template.parameters[key]?.defaultValue as { value?: string } | undefined;
      return dv?.value;
    };
    const c = parseCatalog(value(KEY_PLANS), value(KEY_REWARD_SCROLLS));
    catalogCache = { at: now, catalog: c };
    return c;
  } catch (e) {
    logger.warn("remote config unavailable, using defaults", { error: String(e) });
    return catalogCache?.catalog ?? DEFAULT_CATALOG;
  }
}

function requireUid(req: CallableRequest): string {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in required");
  return uid;
}

const userRef = (uid: string) => db.collection("users").doc(uid);

/** يقرأ الحساب داخل معاملة، وينشئه إن لم يوجد، ويطبّق التجديد/الانتهاء. */
async function load(tx: Transaction, uid: string, c: Catalog, now: number): Promise<Account> {
  const snap = await tx.get(userRef(uid));
  const acc = snap.exists ? (snap.data() as Account) : freshAccount(planById(c, c.freePlanId), now);
  return normalize(acc, c, now);
}

// ---- ensureAccount: يُستدعى بعد تسجيل الدخول ----
export const ensureAccount = onCall({ enforceAppCheck: false }, async (req) => {
  const uid = requireUid(req);
  const c = await catalog();
  const now = Date.now();
  const acc = await db.runTransaction(async (tx) => {
    const a = await load(tx, uid, c, now);
    tx.set(userRef(uid), a);
    return a;
  });
  return publicView(acc);
});

// ---- syncUsage: عمليات الاستهلاك المعلّقة من الهاتف (متطابقة الأثر عند التكرار) ----
export const syncUsage = onCall(async (req) => {
  const uid = requireUid(req);
  const raw = (req.data as { ops?: unknown })?.ops;
  if (!Array.isArray(raw) || raw.length > MAX_OPS_PER_CALL) throw new HttpsError("invalid-argument", "ops");
  const ops: Op[] = raw.map((o) => ({ id: String((o as Op)?.id ?? ""), at: Number((o as Op)?.at) }));
  const c = await catalog();
  const now = Date.now();
  const result = await db.runTransaction(async (tx) => {
    const a = await load(tx, uid, c, now);
    const r = applyOps(a, ops, now);
    tx.set(userRef(uid), r.account);
    return r;
  });
  return { ...publicView(result.account), acknowledged: result.acknowledged };
});

// ---- verifyPurchase: التحقق من اشتراك Google Play وإقراره وربطه بالحساب ----
const publisher = androidpublisher({
  version: "v3",
  auth: new googleAuth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] }),
});

export const verifyPurchase = onCall(async (req) => {
  const uid = requireUid(req);
  const { productId, purchaseToken } = (req.data ?? {}) as { productId?: unknown; purchaseToken?: unknown };
  if (typeof productId !== "string" || typeof purchaseToken !== "string" || purchaseToken.length > 4096) {
    throw new HttpsError("invalid-argument", "purchase");
  }
  const c = await catalog();
  const plan = planForProduct(c, productId);
  if (!plan) throw new HttpsError("failed-precondition", "unknown product");

  const sub = (await publisher.purchases.subscriptionsv2.get({ packageName: PACKAGE_NAME, token: purchaseToken })).data;
  const state = sub.subscriptionState;
  const item = sub.lineItems?.find((li) => li.productId === productId);
  const expiry = item?.expiryTime ? Date.parse(item.expiryTime) : 0;
  const active = (state === "SUBSCRIPTION_STATE_ACTIVE" || state === "SUBSCRIPTION_STATE_IN_GRACE_PERIOD") && expiry > Date.now();
  if (!item || !active) throw new HttpsError("failed-precondition", "not active");

  // رمز الشراء الواحد لحساب واحد فقط
  const tokenRef = db.collection("purchaseTokens").doc(createHash("sha256").update(purchaseToken).digest("hex"));
  const now = Date.now();
  const acc = await db.runTransaction(async (tx) => {
    const owner = await tx.get(tokenRef);
    if (owner.exists && owner.get("uid") !== uid) throw new HttpsError("permission-denied", "token owned by another account");
    const current = await load(tx, uid, c, now);
    const subscription = { productId, purchaseToken, expiry };
    // نفس الخطة (تجديد/استعادة): نحدّث الانتهاء فقط ولا نعيد ملء الرصيد. خطة جديدة: رصيد كامل يبدأ الآن.
    const next: Account = current.planId === plan.id && current.subscription
      ? { ...current, subscription }
      : { ...freshAccount(plan, now, subscription), recentOps: current.recentOps };
    tx.set(tokenRef, { uid, productId });
    tx.set(userRef(uid), next);
    return next;
  });

  if (sub.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") {
    await publisher.purchases.subscriptions.acknowledge({ packageName: PACKAGE_NAME, subscriptionId: productId, token: purchaseToken, requestBody: {} });
  }
  return publicView(acc);
});

// ---- admobSsv: رابط الاستدعاء الذي تضعه في AdMob للإعلان بمكافأة ----
export const admobSsv = onRequest(async (req, res) => {
  const rawQuery = req.originalUrl.split("?")[1] ?? "";
  // AdMob يرسل طلب تحقق فارغًا عند حفظ الرابط في لوحة التحكم
  if (rawQuery.length === 0) {
    res.status(200).send("ok");
    return;
  }
  const p = parseSsvQuery(rawQuery);
  if (!p) {
    res.status(400).send("bad request");
    return;
  }
  const keys = await fetchVerifierKeys();
  const key = keys.find((k) => String(k.keyId) === p.keyId);
  if (!key || !verifySignature(p.message, p.signature, key.pem)) {
    logger.warn("ssv signature rejected", { keyId: p.keyId });
    res.status(403).send("invalid signature");
    return;
  }
  const c = await catalog();
  const now = Date.now();
  const txRef = db.collection("ssvTransactions").doc(createHash("sha256").update(p.transactionId).digest("hex"));
  await db.runTransaction(async (tx) => {
    const seen = await tx.get(txRef);
    if (seen.exists) return; // نفس المعاملة مرتين: لا منح مكرر
    const userSnap = await tx.get(userRef(p.userId));
    if (!userSnap.exists) return;
    const a = normalize(userSnap.data() as Account, c, now);
    tx.set(txRef, { at: now });
    // الكمية من Remote Config دائمًا، لا من الطلب
    tx.set(userRef(p.userId), grantReward(a, c.rewardScrolls));
  });
  res.status(200).send("ok");
});
