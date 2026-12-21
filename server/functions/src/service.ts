// منطق الخادم على Firestore. كل عملية مالية داخل معاملة (transaction) وبمفتاح منع التكرار.
import { createHash, KeyObject, randomUUID } from "node:crypto";
import type { Firestore, Transaction } from "firebase-admin/firestore";
import { AppConfig, DAY_MS, mergeConfig, SUBSCRIPTIONS, Tier, TOKEN_PACKS } from "./config";
import { Envelope, signEnvelope } from "./envelope";
import {
  applyReward, canSpend, closeLease, EMPTY_USER, entitlementBody, issueLease, LeaseRecord, leaseBody, refresh, UserState, utcDay,
} from "./ledger";
import { ACTIVE_STATES, PlayApi } from "./play";

/** خطأ برمز صريح يطابق أنواع الأخطاء في التطبيق (docs/API.md). */
export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string) {
    super(code);
  }
}

const hash = (s: string) => createHash("sha256").update(s).digest("hex");
const TIER_RANK: Record<Tier, number> = { NONE: 0, BASIC: 1, ADVANCED: 2, PRO: 3 };
/** مدة بقاء سجلات الصرف والمكافآت (حقل expireAt لسياسة TTL). */
const RECORD_TTL_MS = 90 * DAY_MS;
const MAX_SPENDS_PER_CALL = 200;

interface LeaseDoc extends LeaseRecord {
  countDay?: string;
  dayCount?: number;
}

export class Service {
  constructor(
    private readonly db: Firestore,
    private readonly play: PlayApi,
    private readonly key: () => KeyObject,
    private readonly now: () => number = Date.now,
  ) {}

  private users = () => this.db.collection("users");

  async config(): Promise<AppConfig> {
    const snap = await this.db.collection("config").doc("app").get();
    return mergeConfig(snap.data());
  }

  private async user(tx: Transaction, uid: string): Promise<UserState> {
    const snap = await tx.get(this.users().doc(uid));
    return { ...EMPTY_USER, ...(snap.data() as Partial<UserState> | undefined) };
  }

  private sign(body: Record<string, unknown>): Envelope {
    return signEnvelope(this.key(), body);
  }

  /** ربط التثبيت بالمستخدم أول مرة؛ تثبيت مربوط بمستخدم آخر يُرفض. */
  /**
   * يربط التثبيت بمستخدم واحد. يُسمح بنقله فقط لمستخدم سجّل بحساب Google
   * (استعادة الرصيد بعد إعادة التثبيت)، ولا يُنقل أبدًا لمستخدم مجهول.
   */
  async bindInstall(uid: string, installId: string, linked = false): Promise<void> {
    if (!/^[A-Za-z0-9-]{8,64}$/.test(installId)) throw new ApiError(400, "invalid_install");
    const ref = this.db.collection("installs").doc(installId);
    await this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) tx.set(ref, { uid, createdAt: this.now() });
      else if (snap.get("uid") === uid) return;
      else if (linked) tx.set(ref, { uid, createdAt: snap.get("createdAt"), movedAt: this.now() });
      else throw new ApiError(403, "install_conflict");
    });
  }

  /** حد معدل بسيط لكل مستخدم في الدقيقة (مستند ينتهي بسياسة TTL). */
  async rateLimit(uid: string, cfg: AppConfig): Promise<void> {
    const minute = Math.floor(this.now() / 60000);
    const ref = this.db.collection("ratelimits").doc(`${uid}_${minute}`);
    await this.db.runTransaction(async (tx) => {
      const count = ((await tx.get(ref)).get("count") as number | undefined) ?? 0;
      if (count >= cfg.requestsPerMinute) throw new ApiError(429, "rate_limited");
      tx.set(ref, { count: count + 1, expireAt: new Date(this.now() + 2 * 60000) });
    });
  }

  async entitlement(uid: string, installId: string): Promise<Envelope> {
    const cfg = await this.config();
    const now = this.now();
    const u = await this.db.runTransaction(async (tx) => {
      const next = refresh(await this.user(tx, uid), now, cfg);
      tx.set(this.users().doc(uid), next);
      return next;
    });
    return this.sign(entitlementBody(u, installId, now));
  }

  /** إيجار جديد لهذا التثبيت: يُغلق السابق ويُعاد غير المصروف منه، ثم يُحجز الجديد. */
  async lease(uid: string, installId: string): Promise<Envelope> {
    const cfg = await this.config();
    const now = this.now();
    const leaseId = randomUUID();
    const lease = await this.db.runTransaction(async (tx) => {
      const installRef = this.db.collection("installs").doc(installId);
      const install = await tx.get(installRef);
      const openId = install.get("openLeaseId") as string | undefined;
      const openRef = openId ? this.db.collection("leases").doc(openId) : null;
      const open = openRef ? ((await tx.get(openRef)).data() as LeaseDoc | undefined) : undefined;
      let u = refresh(await this.user(tx, uid), now, cfg);
      if (open && openRef && !open.closed) {
        u = closeLease(u, open);
        tx.update(openRef, { closed: true });
      }
      const issued = issueLease(u, uid, installId, now, cfg);
      tx.set(this.users().doc(uid), issued.user);
      tx.set(this.db.collection("leases").doc(leaseId), { ...issued.lease, expireAt: new Date(issued.lease.expiresAt + RECORD_TTL_MS) });
      tx.set(installRef, { openLeaseId: leaseId }, { merge: true });
      return issued.lease;
    });
    return this.sign(leaseBody(leaseId, lease));
  }

  /**
   * تسوية الصرف دون اتصال: كل runId يُقبل مرة واحدة فقط (منع الصرف المزدوج).
   * المكرر المقبول سابقًا يُعاد ضمن المقبول كي يحذفه الجهاز.
   */
  async reconcile(uid: string, spends: { runId: string; leaseId: string }[]): Promise<string[]> {
    if (!Array.isArray(spends) || spends.length > MAX_SPENDS_PER_CALL) throw new ApiError(400, "invalid_request");
    const accepted: string[] = [];
    const today = utcDay(this.now());
    for (const s of spends) {
      if (typeof s?.runId !== "string" || typeof s?.leaseId !== "string" || s.runId.length > 100) continue;
      const ok = await this.db.runTransaction(async (tx) => {
        const spendRef = this.db.collection("spends").doc(hash(`${uid}:${s.runId}`));
        const leaseRef = this.db.collection("leases").doc(s.leaseId);
        const [spend, leaseSnap] = await Promise.all([tx.get(spendRef), tx.get(leaseRef)]);
        if (spend.exists) return spend.get("uid") === uid;
        const l = leaseSnap.data() as LeaseDoc | undefined;
        if (!l || l.uid !== uid) return false;
        const dayCount = l.countDay === today ? (l.dayCount ?? 0) : 0;
        if (!canSpend(l, dayCount)) return false;
        // إيجار أُغلق وأُعيد باقيه: الصرف المتأخر يُخصم من الرصيد مباشرة (القراءة قبل أي كتابة)
        const lateCharge = l.closed && !l.unlimited ? await this.user(tx, uid) : null;
        tx.set(spendRef, { uid, leaseId: s.leaseId, at: this.now(), expireAt: new Date(this.now() + RECORD_TTL_MS) });
        tx.update(leaseRef, { accepted: l.accepted + 1, countDay: today, dayCount: dayCount + 1 });
        if (lateCharge) tx.set(this.users().doc(uid), { ...lateCharge, balance: Math.max(0, lateCharge.balance - 1) });
        return true;
      });
      if (ok) accepted.push(s.runId);
    }
    return accepted;
  }

  /** تحقق شراء من Google Play ثم منح الامتياز مرة واحدة لكل رمز شراء. */
  async verifyPurchase(uid: string, installId: string, productId: string, token: string): Promise<Envelope> {
    if (typeof productId !== "string" || typeof token !== "string" || !token || token.length > 4096) throw new ApiError(400, "invalid_request");
    if (TOKEN_PACKS[productId]) await this.verifyPack(uid, productId, token);
    else if (SUBSCRIPTIONS[productId]) await this.verifySubscription(uid, productId, token);
    else throw new ApiError(400, "unknown_product");
    return this.entitlement(uid, installId);
  }

  private async verifyPack(uid: string, productId: string, token: string) {
    const p = await this.play.getProduct(productId, token);
    if (!p) throw new ApiError(402, "purchase_invalid");
    if (p.purchaseState === 2) throw new ApiError(409, "purchase_pending");
    if (p.purchaseState !== 0) throw new ApiError(402, "purchase_invalid");
    const ref = this.db.collection("purchases").doc(hash(token));
    await this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) {
        // الرمز نفسه لا يُحتسب مرتين، ولا يُنقل لمستخدم آخر
        if (snap.get("uid") !== uid) throw new ApiError(409, "purchase_owned_elsewhere");
        return;
      }
      const u = await this.user(tx, uid);
      tx.set(this.users().doc(uid), { ...u, balance: u.balance + TOKEN_PACKS[productId] });
      tx.set(ref, { uid, productId, kind: "pack", amount: TOKEN_PACKS[productId], state: "credited", at: this.now() });
    });
    if (p.acknowledgementState === 0) await this.play.acknowledgeProduct(productId, token);
  }

  private async verifySubscription(uid: string, productId: string, token: string) {
    const s = await this.play.getSubscription(token);
    const item = s?.lineItems?.find((i) => i.productId === productId);
    if (!s || !item) throw new ApiError(402, "purchase_invalid");
    const expiresAt = Date.parse(item.expiryTime);
    if (!ACTIVE_STATES.has(s.subscriptionState) || !(expiresAt > this.now())) throw new ApiError(402, "subscription_inactive");
    await this.applySubscription(uid, productId, token, expiresAt, s.linkedPurchaseToken);
    if (s.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") await this.play.acknowledgeSubscription(productId, token);
  }

  /** الاشتراك يتبع آخر مستخدم تحقّق منه (الاستعادة على هاتف جديد تنقله). */
  private async applySubscription(uid: string, productId: string, token: string, expiresAt: number, linked?: string) {
    const ref = this.db.collection("purchases").doc(hash(token));
    await this.db.runTransaction(async (tx) => {
      const prev = await tx.get(ref);
      const prevUid = prev.get("uid") as string | undefined;
      const u = await this.user(tx, uid);
      const tier = SUBSCRIPTIONS[productId];
      const keepHigher = TIER_RANK[u.tier] > TIER_RANK[tier] && u.tierExpiresAt > this.now() && u.subscriptionToken !== hash(token);
      if (prevUid && prevUid !== uid) {
        const old = await this.user(tx, prevUid);
        if (old.subscriptionToken === hash(token)) tx.set(this.users().doc(prevUid), { ...old, tier: "NONE", tierExpiresAt: 0 });
      }
      if (!keepHigher) tx.set(this.users().doc(uid), { ...u, tier, tierExpiresAt: expiresAt, subscriptionToken: hash(token) });
      tx.set(ref, { uid, productId, kind: "subscription", expiresAt, state: "active", at: this.now() });
      if (linked) tx.set(this.db.collection("purchases").doc(hash(linked)), { state: "replaced" }, { merge: true });
    });
  }

  /** إشعارات Google Play الفورية (RTDN): تجديد، إلغاء، استرداد، سحب. */
  async handleRtdn(message: RtdnMessage): Promise<void> {
    if (message.subscriptionNotification) {
      const { purchaseToken, subscriptionId } = message.subscriptionNotification;
      const ref = this.db.collection("purchases").doc(hash(purchaseToken));
      const uid = (await ref.get()).get("uid") as string | undefined;
      if (!uid) return;
      const s = await this.play.getSubscription(purchaseToken);
      const item = s?.lineItems?.find((i) => i.productId === subscriptionId);
      const revoked = message.subscriptionNotification.notificationType === SUBSCRIPTION_REVOKED;
      const expiresAt = revoked || !item ? this.now() : Date.parse(item.expiryTime);
      await this.db.runTransaction(async (tx) => {
        const u = await this.user(tx, uid);
        if (u.subscriptionToken === hash(purchaseToken)) {
          tx.set(this.users().doc(uid), { ...u, tierExpiresAt: expiresAt, tier: revoked ? "NONE" : u.tier });
        }
        tx.set(ref, { expiresAt, state: revoked ? "revoked" : "active" }, { merge: true });
      });
    }
    if (message.voidedPurchaseNotification) {
      const { purchaseToken } = message.voidedPurchaseNotification;
      const ref = this.db.collection("purchases").doc(hash(purchaseToken));
      await this.db.runTransaction(async (tx) => {
        const snap = await tx.get(ref);
        if (!snap.exists || snap.get("state") === "voided") return;
        const uid = snap.get("uid") as string;
        const u = await this.user(tx, uid);
        if (snap.get("kind") === "pack") {
          // استرداد حزمة: نخصم ما بقي منها (لا رصيد سالب)
          tx.set(this.users().doc(uid), { ...u, balance: Math.max(0, u.balance - (snap.get("amount") as number)) });
        } else if (u.subscriptionToken === hash(purchaseToken)) {
          tx.set(this.users().doc(uid), { ...u, tier: "NONE", tierExpiresAt: 0 });
        }
        tx.update(ref, { state: "voided" });
      });
    }
  }

  /** مكافأة إعلان بعد التحقق من توقيع AdMob. يعيد false إن تجاوزت الحد أو لم تُعرف. */
  async reward(transactionId: string, installId: string, reward: string): Promise<boolean> {
    const cfg = await this.config();
    const install = await this.db.collection("installs").doc(installId).get();
    const uid = install.get("uid") as string | undefined;
    if (!uid) return false;
    const ref = this.db.collection("rewards").doc(hash(transactionId));
    return this.db.runTransaction(async (tx) => {
      if ((await tx.get(ref)).exists) return true;
      const next = applyReward(await this.user(tx, uid), reward, this.now(), cfg);
      tx.set(ref, { uid, reward, granted: next !== null, at: this.now(), expireAt: new Date(this.now() + RECORD_TTL_MS) });
      if (next) tx.set(this.users().doc(uid), next);
      return next !== null;
    });
  }

  /** الإعداد البعيد موقَّعًا (القيم القابلة للتعديل). */
  async signedConfig(): Promise<Envelope> {
    return this.sign({ kind: "config", issuedAt: this.now(), ...(await this.config()) });
  }
}

/** رمز «سحب الاشتراك» في RTDN (يُنهي الامتياز فورًا). */
export const SUBSCRIPTION_REVOKED = 12;

export interface RtdnMessage {
  packageName?: string;
  subscriptionNotification?: { notificationType: number; purchaseToken: string; subscriptionId: string };
  voidedPurchaseNotification?: { purchaseToken: string; productType?: number };
}
