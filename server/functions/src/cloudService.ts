// ربط حساب المستخدم بمنصة سحابية: حالة OAuth لمرة واحدة، ورموز مشفّرة لكل مستخدم، وتحديثها عند الحاجة.
import { createCipheriv, createDecipheriv, randomBytes } from "node:crypto";
import type { Firestore } from "firebase-admin/firestore";
import { CLOUD_PLATFORMS, CloudAuthError, CloudPlatform, CloudPlatformId, CloudTokens, CloudUpstreamError, SmartThings, Tuya } from "./cloud";
import { ApiError } from "./service";

/** مدة صلاحية حالة OAuth (من فتح صفحة الدخول حتى العودة). */
const STATE_TTL_MS = 10 * 60 * 1000;
/** يُحدَّث الرمز قبل انتهائه بدقيقة. */
const REFRESH_MARGIN_MS = 60 * 1000;

/** محتوى السر CLOUD_CREDENTIALS (JSON). أي منصة غائبة تبقى غير مفعّلة. */
export interface CloudCredentials {
  tokenKey?: string;
  redirectUrl?: string;
  smartthings?: { clientId: string; clientSecret: string };
  tuya?: { clientId: string; clientSecret: string; host: string; authUrl: string };
}

/** يبني المنصات المفعّلة من السر؛ السر الفارغ ({}) يعني لا منصات. */
export function platformsFrom(c: CloudCredentials, defaultRedirect: string): Partial<Record<CloudPlatformId, CloudPlatform>> {
  const redirect = c.redirectUrl || defaultRedirect;
  const out: Partial<Record<CloudPlatformId, CloudPlatform>> = {};
  if (c.smartthings?.clientId && c.smartthings.clientSecret) out.smartthings = new SmartThings(c.smartthings.clientId, c.smartthings.clientSecret, redirect);
  if (c.tuya?.clientId && c.tuya.clientSecret && c.tuya.host && c.tuya.authUrl) {
    out.tuya = new Tuya(c.tuya.clientId, c.tuya.clientSecret, c.tuya.host.replace(/\/$/, ""), c.tuya.authUrl, redirect);
  }
  return out;
}

/** مفتاح AES-256 من السر (32 بايت بترميز base64)، أو null إن غاب. */
export function tokenKeyFrom(c: CloudCredentials): Buffer | null {
  const k = c.tokenKey ? Buffer.from(c.tokenKey, "base64") : null;
  return k && k.length === 32 ? k : null;
}

/** تشفير AES-256-GCM مربوط بالمستخدم والمنصة (لا يصلح المستند إن نُقل لمستخدم آخر). */
export function seal(key: Buffer, aad: string, t: CloudTokens): string {
  const iv = randomBytes(12);
  const c = createCipheriv("aes-256-gcm", key, iv).setAAD(Buffer.from(aad));
  const data = Buffer.concat([c.update(JSON.stringify(t), "utf8"), c.final()]);
  return [iv, c.getAuthTag(), data].map((b) => b.toString("base64")).join(".");
}

export function open(key: Buffer, aad: string, sealed: string): CloudTokens {
  const [iv, tag, data] = sealed.split(".").map((s) => Buffer.from(s, "base64"));
  const d = createDecipheriv("aes-256-gcm", key, iv).setAAD(Buffer.from(aad));
  d.setAuthTag(tag);
  return JSON.parse(Buffer.concat([d.update(data), d.final()]).toString("utf8")) as CloudTokens;
}

export class CloudService {
  constructor(
    private readonly db: Firestore,
    private readonly platforms: Partial<Record<CloudPlatformId, CloudPlatform>>,
    private readonly key: Buffer | null,
    private readonly now: () => number = Date.now,
  ) {}

  /** المنصات الجاهزة (لها بيانات اعتماد ومفتاح تشفير). */
  configured(): CloudPlatformId[] {
    return this.key ? CLOUD_PLATFORMS.filter((p) => this.platforms[p]) : [];
  }

  private platform(id: unknown): [CloudPlatformId, CloudPlatform] {
    if (!CLOUD_PLATFORMS.includes(id as CloudPlatformId)) throw new ApiError(400, "invalid_platform");
    const p = this.platforms[id as CloudPlatformId];
    if (!p || !this.key) throw new ApiError(503, "cloud_not_configured");
    return [id as CloudPlatformId, p];
  }

  private link = (uid: string, id: CloudPlatformId) => this.db.collection("cloudLinks").doc(`${uid}_${id}`);

  /** يبدأ الربط: حالة عشوائية لمرة واحدة مرتبطة بالمستخدم، ورابط صفحة الدخول. */
  async start(uid: string, platform: unknown): Promise<string> {
    const [id, p] = this.platform(platform);
    const state = randomBytes(24).toString("base64url");
    await this.db.collection("cloudStates").doc(state).set({ uid, platform: id, expireAt: new Date(this.now() + STATE_TTL_MS) });
    return p.authorizeUrl(state);
  }

  /** عودة المستخدم من صفحة المنصة: الحالة تُستهلك مرة واحدة، ثم يُبادَل الرمز ويُخزَّن مشفّرًا. */
  async callback(state: string, code: string): Promise<CloudPlatformId> {
    if (!/^[A-Za-z0-9_-]{16,64}$/.test(state) || !code) throw new ApiError(400, "invalid_state");
    const ref = this.db.collection("cloudStates").doc(state);
    const s = await this.db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) return null;
      tx.delete(ref);
      return snap.data() as { uid: string; platform: CloudPlatformId; expireAt: { toMillis(): number } };
    });
    if (!s || s.expireAt.toMillis() < this.now()) throw new ApiError(400, "invalid_state");
    const [id, p] = this.platform(s.platform);
    const tokens = await p.exchange(code).catch((e) => {
      throw e instanceof CloudAuthError ? new ApiError(400, "cloud_denied") : new ApiError(502, "cloud_unreachable");
    });
    await this.save(s.uid, id, tokens);
    return id;
  }

  private async save(uid: string, id: CloudPlatformId, t: CloudTokens) {
    await this.link(uid, id).set({ sealed: seal(this.key!, `${uid}:${id}`, t), updatedAt: this.now() });
  }

  /** ينفّذ [fn] برموز المستخدم: تحديث قبل الانتهاء، وإعادة محاولة واحدة بعد تحديث إن رُفض الرمز. */
  private async withTokens<T>(uid: string, platform: unknown, fn: (p: CloudPlatform, t: CloudTokens) => Promise<T>): Promise<T> {
    const [id, p] = this.platform(platform);
    const snap = await this.link(uid, id).get();
    if (!snap.exists) throw new ApiError(404, "cloud_not_linked");
    let t = open(this.key!, `${uid}:${id}`, snap.get("sealed") as string);
    const renew = async () => {
      t = await p.refresh(t).catch(() => {
        throw new ApiError(409, "cloud_relink");
      });
      await this.save(uid, id, t);
    };
    try {
      if (t.expiresAt - REFRESH_MARGIN_MS < this.now()) await renew();
      try {
        return await fn(p, t);
      } catch (e) {
        if (!(e instanceof CloudAuthError)) throw e;
        await renew();
        return await fn(p, t);
      }
    } catch (e) {
      if (e instanceof ApiError) throw e;
      if (e instanceof CloudAuthError) throw new ApiError(409, "cloud_relink");
      if (e instanceof CloudUpstreamError) throw new ApiError(502, "cloud_unreachable");
      throw e;
    }
  }

  devices = (uid: string, platform: unknown) => this.withTokens(uid, platform, (p, t) => p.devices(t));

  scenes = (uid: string, platform: unknown) => this.withTokens(uid, platform, (p, t) => p.scenes(t));

  async command(uid: string, platform: unknown, deviceId: unknown, attribute: unknown, value: unknown): Promise<void> {
    if (typeof deviceId !== "string" || typeof attribute !== "string" || typeof value !== "string" || !deviceId || !attribute) {
      throw new ApiError(400, "invalid_command");
    }
    await this.withTokens(uid, platform, (p, t) => p.command(t, deviceId, attribute, value));
  }

  async runScene(uid: string, platform: unknown, sceneId: unknown): Promise<void> {
    if (typeof sceneId !== "string" || !sceneId) throw new ApiError(400, "invalid_command");
    await this.withTokens(uid, platform, (p, t) => p.runScene(t, sceneId));
  }

  /** فك الربط: حذف الرموز من الخادم نهائيًا. */
  async unlink(uid: string, platform: unknown): Promise<void> {
    if (!CLOUD_PLATFORMS.includes(platform as CloudPlatformId)) throw new ApiError(400, "invalid_platform");
    await this.link(uid, platform as CloudPlatformId).delete();
  }
}
