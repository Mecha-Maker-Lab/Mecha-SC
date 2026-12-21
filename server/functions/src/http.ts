// طبقة HTTP: التحقق من App Check (Play Integrity) وهوية Firebase وربط التثبيت، ثم التوجيه إلى Service.
import type { Request, Response } from "express";
import { ApiError, Service } from "./service";
import { REWARD_KINDS } from "./config";
import { KeySource, verifySsv } from "./ssv";
import { CloudService } from "./cloudService";

/** التطبيق يُفتح بعد الربط بهذا الرابط (لا يحمل أي سر). */
export const APP_RETURN = "supercontroller://cloud";

/** ما يلزم للتحقق من الطلب (يُستبدل في الاختبارات). */
export interface Verifiers {
  appCheck(token: string): Promise<boolean>;
  /** linked: المستخدم مسجَّل بحساب Google (ليس مجهولًا). */
  idToken(token: string): Promise<{ uid: string; linked: boolean } | null>;
}

type Handler = (uid: string, installId: string, body: Record<string, unknown>) => Promise<unknown>;

export function routes(service: Service, cloud?: CloudService): Record<string, Handler> {
  const c = () => {
    if (!cloud) throw new ApiError(503, "cloud_not_configured");
    return cloud;
  };
  return {
    "/v1/entitlement": async (uid, install) => ({ envelope: await service.entitlement(uid, install) }),
    "/v1/lease": async (uid, install) => ({ envelope: await service.lease(uid, install) }),
    "/v1/lease/reconcile": async (uid, _install, body) => ({ accepted: await service.reconcile(uid, body.spends as { runId: string; leaseId: string }[]) }),
    "/v1/purchases/verify": async (uid, install, body) => ({
      envelope: await service.verifyPurchase(uid, install, body.productId as string, body.purchaseToken as string),
    }),
    "/v1/config": async () => ({ envelope: await service.signedConfig() }),
    // المنصات السحابية: الرموز تبقى في الخادم مشفّرة، والتطبيق يطلب العمليات فقط
    "/v1/cloud/platforms": async () => ({ platforms: cloud?.configured() ?? [] }),
    "/v1/cloud/start": async (uid, _install, body) => ({ url: await c().start(uid, body.platform) }),
    "/v1/cloud/devices": async (uid, _install, body) => ({ devices: await c().devices(uid, body.platform) }),
    "/v1/cloud/scenes": async (uid, _install, body) => ({ scenes: await c().scenes(uid, body.platform) }),
    "/v1/cloud/command": async (uid, _install, body) => {
      await c().command(uid, body.platform, body.deviceId, body.attribute, body.value);
      return { done: true };
    },
    "/v1/cloud/scene": async (uid, _install, body) => {
      await c().runScene(uid, body.platform, body.sceneId);
      return { done: true };
    },
    "/v1/cloud/unlink": async (uid, _install, body) => {
      await c().unlink(uid, body.platform);
      return { done: true };
    },
  };
}

const send = (res: Response, status: number, body: unknown) => {
  res.status(status).set("Cache-Control", "no-store").json(body);
};

/** المعالج الرئيسي لكل مسارات /v1. لا يُسجَّل أي رمز أو بيانات شخصية. */
export function makeApi(service: Service, verifiers: Verifiers, ssvKeys: KeySource, cloud?: CloudService) {
  const table = routes(service, cloud);
  return async (req: Request, res: Response): Promise<void> => {
    try {
      // AdMob يستدعي هذا المسار مباشرة (GET) والتوقيع هو الحماية
      if (req.method === "GET" && req.path === "/v1/rewards/ssv") {
        const raw = req.originalUrl.split("?")[1] ?? "";
        const r = await verifySsv(raw, ssvKeys);
        if (!r) return send(res, 400, { error: "invalid_signature" });
        if (!REWARD_KINDS.includes(r.customData as never)) return send(res, 200, { granted: false });
        return send(res, 200, { granted: await service.reward(r.transactionId, r.userId, r.customData) });
      }
      // عودة المستخدم من صفحة دخول المنصة: الحالة لمرة واحدة هي الحماية، ثم يُعاد فتح التطبيق
      if (req.method === "GET" && req.path === "/v1/cloud/callback") {
        const q = req.query as Record<string, unknown>;
        let to = `${APP_RETURN}?result=error`;
        try {
          if (!cloud) throw new ApiError(503, "cloud_not_configured");
          const platform = await cloud.callback(String(q.state ?? ""), String(q.code ?? ""));
          to = `${APP_RETURN}?result=ok&platform=${platform}`;
        } catch (e) {
          to = `${APP_RETURN}?result=error&code=${e instanceof ApiError ? e.code : "internal"}`;
        }
        res.set("Cache-Control", "no-store").redirect(302, to);
        return;
      }
      const handler = table[req.path];
      if (req.method !== "POST" || !handler) return send(res, 404, { error: "not_found" });
      const appCheck = req.header("X-Firebase-AppCheck");
      if (!appCheck || !(await verifiers.appCheck(appCheck))) return send(res, 401, { error: "app_check_failed" });
      const bearer = req.header("Authorization")?.match(/^Bearer (.+)$/)?.[1];
      const user = bearer ? await verifiers.idToken(bearer) : null;
      if (!user) return send(res, 401, { error: "unauthenticated" });
      const uid = user.uid;
      const installId = req.header("X-Install-Id") ?? "";
      await service.rateLimit(uid, await service.config());
      await service.bindInstall(uid, installId, user.linked);
      const body = (typeof req.body === "object" && req.body) || {};
      send(res, 200, await handler(uid, installId, body as Record<string, unknown>));
    } catch (e) {
      if (e instanceof ApiError) return send(res, e.status, { error: e.code });
      console.error("internal_error", (e as Error).name);
      send(res, 500, { error: "internal" });
    }
  };
}
