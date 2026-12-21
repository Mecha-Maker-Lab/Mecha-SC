// طبقة HTTP: التحقق من App Check (Play Integrity) وهوية Firebase وربط التثبيت، ثم التوجيه إلى Service.
import type { Request, Response } from "express";
import { ApiError, Service } from "./service";
import { REWARD_KINDS } from "./config";
import { KeySource, verifySsv } from "./ssv";

/** ما يلزم للتحقق من الطلب (يُستبدل في الاختبارات). */
export interface Verifiers {
  appCheck(token: string): Promise<boolean>;
  /** linked: المستخدم مسجَّل بحساب Google (ليس مجهولًا). */
  idToken(token: string): Promise<{ uid: string; linked: boolean } | null>;
}

type Handler = (uid: string, installId: string, body: Record<string, unknown>) => Promise<unknown>;

export function routes(service: Service): Record<string, Handler> {
  return {
    "/v1/entitlement": async (uid, install) => ({ envelope: await service.entitlement(uid, install) }),
    "/v1/lease": async (uid, install) => ({ envelope: await service.lease(uid, install) }),
    "/v1/lease/reconcile": async (uid, _install, body) => ({ accepted: await service.reconcile(uid, body.spends as { runId: string; leaseId: string }[]) }),
    "/v1/purchases/verify": async (uid, install, body) => ({
      envelope: await service.verifyPurchase(uid, install, body.productId as string, body.purchaseToken as string),
    }),
    "/v1/config": async () => ({ envelope: await service.signedConfig() }),
  };
}

const send = (res: Response, status: number, body: unknown) => {
  res.status(status).set("Cache-Control", "no-store").json(body);
};

/** المعالج الرئيسي لكل مسارات /v1. لا يُسجَّل أي رمز أو بيانات شخصية. */
export function makeApi(service: Service, verifiers: Verifiers, ssvKeys: KeySource) {
  const table = routes(service);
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
