// المنصات السحابية (SmartThings وTuya): تبادل رمز OAuth وتحديثه والاستدعاءات الموقَّعة تتم هنا فقط،
// فلا يصل سر أي منصة إلى التطبيق. الدوال تستقبل fetch لتُستبدل في الاختبارات.
import { createHash, createHmac, randomUUID } from "node:crypto";

export type CloudPlatformId = "smartthings" | "tuya";
export const CLOUD_PLATFORMS: readonly CloudPlatformId[] = ["smartthings", "tuya"];

/** رموز المستخدم لدى المنصة (تُخزَّن مشفّرة). extra: معرّف المستخدم في Tuya. */
export interface CloudTokens {
  access: string;
  refresh: string;
  expiresAt: number;
  extra?: Record<string, string>;
}

/** نوع الجهاز بأسماء التطبيق (DeviceKind). */
export type Kind = "LIGHT" | "PLUG" | "SWITCH" | "TV" | "SPEAKER" | "AC" | "FAN" | "LOCK" | "SENSOR" | "OTHER";

export interface CloudDevice {
  id: string;
  name: string;
  kind: Kind;
  on: boolean | null;
}

export interface CloudScene {
  id: string;
  name: string;
}

/** المنصة رفضت الرمز (يُجرَّب التحديث مرة ثم يُطلب الربط من جديد). */
export class CloudAuthError extends Error {}

/** المنصة لم تُجب أو أعادت خطأ. */
export class CloudUpstreamError extends Error {}

export interface CloudPlatform {
  authorizeUrl(state: string): string;
  exchange(code: string): Promise<CloudTokens>;
  refresh(t: CloudTokens): Promise<CloudTokens>;
  devices(t: CloudTokens): Promise<CloudDevice[]>;
  command(t: CloudTokens, deviceId: string, attribute: string, value: string): Promise<void>;
  scenes(t: CloudTokens): Promise<CloudScene[]>;
  runScene(t: CloudTokens, sceneId: string): Promise<void>;
}

export type Fetch = (url: string, init?: RequestInit) => Promise<Response>;

const MAX_DEVICES = 100;
const TIMEOUT_MS = 10_000;

/** طلب بمهلة؛ 401/403 تعني رمزًا مرفوضًا. */
async function call(fetcher: Fetch, url: string, init: RequestInit): Promise<unknown> {
  let res: Response;
  try {
    res = await fetcher(url, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) });
  } catch {
    throw new CloudUpstreamError("unreachable");
  }
  if (res.status === 401 || res.status === 403) throw new CloudAuthError("auth");
  if (!res.ok) throw new CloudUpstreamError(`status_${res.status}`);
  return res.status === 204 ? {} : res.json();
}

/** تحويل قيمة نصية إلى JSON إن أمكن (true و12 وغيرها)، وإلا تبقى نصًا. */
function parseValue(v: string): unknown {
  try {
    return JSON.parse(v);
  } catch {
    return v;
  }
}

// ——— SmartThings: OAuth 2.0 وREST ———

const ST_API = "https://api.smartthings.com";
const ST_SCOPES = "r:devices:* x:devices:* r:scenes:* x:scenes:* r:locations:*";

const ST_KINDS: Record<string, Kind> = {
  Light: "LIGHT", SmartPlug: "PLUG", Switch: "SWITCH", Television: "TV", Speaker: "SPEAKER", NetworkAudio: "SPEAKER",
  AirConditioner: "AC", Fan: "FAN", SmartLock: "LOCK", MotionSensor: "SENSOR", ContactSensor: "SENSOR", Thermostat: "AC",
};

interface StDevice {
  deviceId: string;
  label?: string;
  name?: string;
  components?: { id: string; capabilities?: { id: string }[]; categories?: { name: string }[] }[];
}

export class SmartThings implements CloudPlatform {
  constructor(private readonly clientId: string, private readonly clientSecret: string, private readonly redirect: string, private readonly fetcher: Fetch = fetch) {}

  authorizeUrl(state: string): string {
    const q = new URLSearchParams({ client_id: this.clientId, response_type: "code", redirect_uri: this.redirect, scope: ST_SCOPES, state });
    return `${ST_API}/oauth/authorize?${q}`;
  }

  private async token(params: Record<string, string>): Promise<CloudTokens> {
    const basic = Buffer.from(`${this.clientId}:${this.clientSecret}`).toString("base64");
    const r = (await call(this.fetcher, `${ST_API}/oauth/token`, {
      method: "POST",
      headers: { Authorization: `Basic ${basic}`, "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ client_id: this.clientId, ...params }).toString(),
    })) as { access_token?: string; refresh_token?: string; expires_in?: number };
    if (!r.access_token || !r.refresh_token) throw new CloudAuthError("token");
    return { access: r.access_token, refresh: r.refresh_token, expiresAt: Date.now() + (r.expires_in ?? 0) * 1000 };
  }

  exchange(code: string) {
    return this.token({ grant_type: "authorization_code", code, redirect_uri: this.redirect });
  }

  refresh(t: CloudTokens) {
    return this.token({ grant_type: "refresh_token", refresh_token: t.refresh });
  }

  private get = (t: CloudTokens, path: string) => call(this.fetcher, `${ST_API}${path}`, { headers: { Authorization: `Bearer ${t.access}` } });

  private post = (t: CloudTokens, path: string, body: unknown) =>
    call(this.fetcher, `${ST_API}${path}`, { method: "POST", headers: { Authorization: `Bearer ${t.access}`, "Content-Type": "application/json" }, body: JSON.stringify(body) });

  async devices(t: CloudTokens): Promise<CloudDevice[]> {
    const r = (await this.get(t, "/v1/devices")) as { items?: StDevice[] };
    const items = (r.items ?? []).slice(0, MAX_DEVICES);
    return Promise.all(items.map(async (d) => {
      const main = d.components?.find((c) => c.id === "main") ?? d.components?.[0];
      const hasSwitch = main?.capabilities?.some((c) => c.id === "switch") ?? false;
      const kind = ST_KINDS[main?.categories?.[0]?.name ?? ""] ?? (hasSwitch ? "SWITCH" : "OTHER");
      // حالة التشغيل فقط للأجهزة ذات المفتاح (طلب لكل جهاز)
      let on: boolean | null = null;
      if (hasSwitch) {
        const s = (await this.get(t, `/v1/devices/${encodeURIComponent(d.deviceId)}/status`).catch(() => null)) as
          { components?: { main?: { switch?: { switch?: { value?: string } } } } } | null;
        const v = s?.components?.main?.switch?.switch?.value;
        on = v === "on" ? true : v === "off" ? false : null;
      }
      return { id: d.deviceId, name: d.label || d.name || d.deviceId, kind, on };
    }));
  }

  /** power ← switch on/off؛ level ← switchLevel؛ غيرها: القدرة = الخاصية والأمر = القيمة. */
  async command(t: CloudTokens, deviceId: string, attribute: string, value: string): Promise<void> {
    const cmd =
      attribute === "power" ? { component: "main", capability: "switch", command: value === "on" ? "on" : "off" }
      : attribute === "level" ? { component: "main", capability: "switchLevel", command: "setLevel", arguments: [Number(value)] }
      : { component: "main", capability: attribute, command: value };
    await this.post(t, `/v1/devices/${encodeURIComponent(deviceId)}/commands`, { commands: [cmd] });
  }

  async scenes(t: CloudTokens): Promise<CloudScene[]> {
    const r = (await this.get(t, "/v1/scenes")) as { items?: { sceneId: string; sceneName?: string }[] };
    return (r.items ?? []).map((s) => ({ id: s.sceneId, name: s.sceneName ?? s.sceneId }));
  }

  async runScene(t: CloudTokens, sceneId: string): Promise<void> {
    await this.post(t, `/v1/scenes/${encodeURIComponent(sceneId)}/execute`, {});
  }
}

// ——— Tuya: OpenAPI بتوقيع HMAC-SHA256 ———

const TUYA_KINDS: Record<string, Kind> = {
  dj: "LIGHT", dd: "LIGHT", xdd: "LIGHT", fwd: "LIGHT", dc: "LIGHT",
  cz: "PLUG", pc: "PLUG", kg: "SWITCH", tdq: "SWITCH", cl: "SWITCH",
  kt: "AC", fs: "FAN", ms: "LOCK", ds: "TV", wsdcg: "SENSOR", pir: "SENSOR", mcs: "SENSOR", ywbj: "SENSOR", sj: "SENSOR",
};
const TUYA_SWITCHES = ["switch_led", "switch_1", "switch"];

/** نص التوقيع حسب مستند Tuya: الطريقة، وSHA-256 للجسم، وسطر رؤوس فارغ، والمسار مع الاستعلام مرتبًا. */
export function tuyaStringToSign(method: string, path: string, body: string): string {
  const [uri, query] = path.split("?");
  const sorted = query ? `?${query.split("&").sort().join("&")}` : "";
  return [method, createHash("sha256").update(body).digest("hex"), "", `${uri}${sorted}`].join("\n");
}

/** التوقيع: HMAC-SHA256(client_id + access_token + t + nonce + stringToSign) بأحرف كبيرة. */
export function tuyaSign(secret: string, clientId: string, accessToken: string, t: string, nonce: string, stringToSign: string): string {
  return createHmac("sha256", secret).update(clientId + accessToken + t + nonce + stringToSign, "utf8").digest("hex").toUpperCase();
}

interface TuyaResponse {
  success?: boolean;
  code?: number;
  result?: unknown;
}

/** رموز Tuya لانتهاء الرمز أو عدم صلاحيته. */
const TUYA_AUTH_CODES = new Set([1010, 1011, 1106]);

export class Tuya implements CloudPlatform {
  /**
   * host: مركز البيانات (مثل https://openapi.tuyaeu.com). authUrl: رابط صفحة التفويض كما يعرضه
   * Tuya Developer Platform ‏(Link App Account ← OAuth 2.0)، ويُضاف إليه state وredirect_uri.
   */
  constructor(
    private readonly clientId: string,
    private readonly secret: string,
    private readonly host: string,
    private readonly authUrl: string,
    private readonly redirect: string,
    private readonly fetcher: Fetch = fetch,
    private readonly clock: () => number = Date.now,
  ) {}

  authorizeUrl(state: string): string {
    const url = new URL(this.authUrl);
    url.searchParams.set("state", state);
    if (!url.searchParams.has("redirect_uri")) url.searchParams.set("redirect_uri", this.redirect);
    return url.toString();
  }

  private async request(method: string, path: string, accessToken: string, body?: unknown): Promise<unknown> {
    const payload = body === undefined ? "" : JSON.stringify(body);
    const t = String(this.clock());
    const nonce = randomUUID();
    const sign = tuyaSign(this.secret, this.clientId, accessToken, t, nonce, tuyaStringToSign(method, path, payload));
    const headers: Record<string, string> = { client_id: this.clientId, t, nonce, sign, sign_method: "HMAC-SHA256" };
    if (accessToken) headers.access_token = accessToken;
    if (payload) headers["Content-Type"] = "application/json";
    const r = (await call(this.fetcher, `${this.host}${path}`, { method, headers, body: payload || undefined })) as TuyaResponse;
    if (!r.success) throw TUYA_AUTH_CODES.has(r.code ?? 0) ? new CloudAuthError(`tuya_${r.code}`) : new CloudUpstreamError(`tuya_${r.code}`);
    return r.result;
  }

  private tokens(r: unknown): CloudTokens {
    const v = r as { access_token?: string; refresh_token?: string; expire_time?: number; uid?: string };
    if (!v.access_token || !v.refresh_token || !v.uid) throw new CloudAuthError("token");
    return { access: v.access_token, refresh: v.refresh_token, expiresAt: this.clock() + (v.expire_time ?? 0) * 1000, extra: { uid: v.uid } };
  }

  async exchange(code: string): Promise<CloudTokens> {
    return this.tokens(await this.request("GET", `/v1.0/token?grant_type=2&code=${encodeURIComponent(code)}`, ""));
  }

  async refresh(t: CloudTokens): Promise<CloudTokens> {
    const next = this.tokens(await this.request("GET", `/v1.0/token/${encodeURIComponent(t.refresh)}`, ""));
    return { ...next, extra: { ...t.extra, ...next.extra } };
  }

  private uid(t: CloudTokens): string {
    const uid = t.extra?.uid;
    if (!uid) throw new CloudAuthError("uid");
    return encodeURIComponent(uid);
  }

  async devices(t: CloudTokens): Promise<CloudDevice[]> {
    const list = ((await this.request("GET", `/v1.0/users/${this.uid(t)}/devices`, t.access)) ?? []) as
      { id: string; name?: string; category?: string; status?: { code: string; value: unknown }[] }[];
    return list.slice(0, MAX_DEVICES).map((d) => {
      const sw = d.status?.find((s) => TUYA_SWITCHES.includes(s.code));
      return { id: d.id, name: d.name || d.id, kind: TUYA_KINDS[d.category ?? ""] ?? (sw ? "SWITCH" : "OTHER"), on: typeof sw?.value === "boolean" ? sw.value : null };
    });
  }

  /** power ← أول رمز مفتاح في حالة الجهاز؛ غيرها: الخاصية = رمز Tuya والقيمة JSON إن أمكن. */
  async command(t: CloudTokens, deviceId: string, attribute: string, value: string): Promise<void> {
    const id = encodeURIComponent(deviceId);
    let code = attribute;
    let v: unknown = parseValue(value);
    if (attribute === "power") {
      const d = (await this.request("GET", `/v1.0/devices/${id}`, t.access)) as { status?: { code: string }[] };
      code = d.status?.map((s) => s.code).find((c) => TUYA_SWITCHES.includes(c)) ?? "switch_1";
      v = value === "on";
    }
    await this.request("POST", `/v1.0/devices/${id}/commands`, t.access, { commands: [{ code, value: v }] });
  }

  async scenes(t: CloudTokens): Promise<CloudScene[]> {
    const homes = ((await this.request("GET", `/v1.0/users/${this.uid(t)}/homes`, t.access)) ?? []) as { home_id: number | string }[];
    const out: CloudScene[] = [];
    for (const h of homes) {
      const list = ((await this.request("GET", `/v1.0/homes/${h.home_id}/scenes`, t.access)) ?? []) as { scene_id: string; name?: string }[];
      // معرّف المشهد يحمل البيت لأن التشغيل يحتاجه
      list.forEach((s) => out.push({ id: `${h.home_id}:${s.scene_id}`, name: s.name ?? s.scene_id }));
    }
    return out;
  }

  async runScene(t: CloudTokens, sceneId: string): Promise<void> {
    const [home, scene] = sceneId.split(":");
    if (!home || !scene) throw new CloudUpstreamError("scene");
    await this.request("POST", `/v1.0/homes/${encodeURIComponent(home)}/scenes/${encodeURIComponent(scene)}/trigger`, t.access);
  }
}
