// Google Play Developer API (androidpublisher v3) عبر REST بحساب الخدمة الافتراضي للدوال.
// يجب ربط حساب الخدمة في Play Console (خطوات في docs/SERVER_SETUP.md).
import { GoogleAuth } from "google-auth-library";
import { PACKAGE_NAME } from "./config";

/** شراء لمرة واحدة (حزمة رموز). purchaseState: 0 مشترى، 1 ملغى، 2 معلّق. */
export interface ProductPurchase {
  purchaseState: number;
  acknowledgementState: number;
  consumptionState: number;
}

/** اشتراك (subscriptionsv2). */
export interface SubscriptionPurchase {
  subscriptionState: string;
  acknowledgementState: string;
  linkedPurchaseToken?: string;
  lineItems: { productId: string; expiryTime: string }[];
}

/** الواجهة التي يستخدمها المنطق (تُستبدل بنسخة وهمية في الاختبارات). */
export interface PlayApi {
  getProduct(productId: string, token: string): Promise<ProductPurchase | null>;
  acknowledgeProduct(productId: string, token: string): Promise<void>;
  getSubscription(token: string): Promise<SubscriptionPurchase | null>;
  acknowledgeSubscription(productId: string, token: string): Promise<void>;
}

const BASE = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE_NAME}/purchases`;

export class GooglePlayApi implements PlayApi {
  private readonly auth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });

  private async call<T>(method: "GET" | "POST", url: string): Promise<T | null> {
    const client = await this.auth.getClient();
    try {
      const res = await client.request<T>({ url, method, data: method === "POST" ? {} : undefined });
      return res.data ?? null;
    } catch (e: unknown) {
      // 404/410: الرمز غير صالح أو منتهٍ ⇒ ليس شراءً صالحًا
      const status = (e as { response?: { status?: number } }).response?.status;
      if (status === 404 || status === 410 || status === 400) return null;
      throw e;
    }
  }

  getProduct(productId: string, token: string) {
    return this.call<ProductPurchase>("GET", `${BASE}/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}`);
  }

  async acknowledgeProduct(productId: string, token: string) {
    await this.call("POST", `${BASE}/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`);
  }

  getSubscription(token: string) {
    return this.call<SubscriptionPurchase>("GET", `${BASE}/subscriptionsv2/tokens/${encodeURIComponent(token)}`);
  }

  async acknowledgeSubscription(productId: string, token: string) {
    await this.call("POST", `${BASE}/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`);
  }
}

/** حالات الاشتراك التي تمنح المستوى ما دام لم ينتهِ. */
export const ACTIVE_STATES = new Set(["SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "SUBSCRIPTION_STATE_CANCELED"]);
