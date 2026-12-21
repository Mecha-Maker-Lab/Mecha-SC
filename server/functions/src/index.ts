// نقاط الدخول: api (كل مسارات /v1) وrtdn (إشعارات Google Play عبر Pub/Sub).
import { initializeApp } from "firebase-admin/app";
import { getAppCheck } from "firebase-admin/app-check";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { onRequest } from "firebase-functions/v2/https";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { defineSecret } from "firebase-functions/params";
import { REGION } from "./config";
import { loadPrivateKey } from "./envelope";
import { makeApi } from "./http";
import { GooglePlayApi } from "./play";
import { RtdnMessage, Service } from "./service";
import { CloudCredentials, CloudService, platformsFrom, tokenKeyFrom } from "./cloudService";
import { googleKeys } from "./ssv";

initializeApp();

/** مفتاح التوقيع الخاص في Secret Manager فقط. */
const signingKey = defineSecret("ENTITLEMENT_SIGNING_KEY");

/** بيانات اعتماد SmartThings وTuya ومفتاح تشفير الرموز (JSON). يكفي "{}" حتى يجهّز المالك المنصات. */
const cloudCredentials = defineSecret("CLOUD_CREDENTIALS");

let service: Service | null = null;
const getService = () => {
  if (!service) {
    const key = loadPrivateKey(signingKey.value());
    service = new Service(getFirestore(), new GooglePlayApi(), () => key);
  }
  return service;
};

let cloud: CloudService | null = null;
const getCloud = () => {
  if (!cloud) {
    let creds: CloudCredentials = {};
    try {
      creds = JSON.parse(cloudCredentials.value() || "{}") as CloudCredentials;
    } catch {
      console.error("cloud_credentials_invalid");
    }
    const project = process.env.GCLOUD_PROJECT ?? "";
    const redirect = `https://${REGION}-${project}.cloudfunctions.net/api/v1/cloud/callback`;
    cloud = new CloudService(getFirestore(), platformsFrom(creds, redirect), tokenKeyFrom(creds));
  }
  return cloud;
};

const verifiers = {
  appCheck: async (token: string) => {
    try {
      await getAppCheck().verifyToken(token);
      return true;
    } catch {
      return false;
    }
  },
  idToken: async (token: string) => {
    try {
      const t = await getAuth().verifyIdToken(token);
      return { uid: t.uid, linked: t.firebase.sign_in_provider === "google.com" };
    } catch {
      return null;
    }
  },
};

export const api = onRequest(
  { region: REGION, secrets: [signingKey, cloudCredentials], maxInstances: 10, concurrency: 40, memory: "256MiB", timeoutSeconds: 30 },
  (req, res) => makeApi(getService(), verifiers, googleKeys, getCloud())(req, res),
);

/** الموضوع الذي يربطه المالك في Play Console ‏(Monetization setup ← Real-time notifications). */
export const rtdn = onMessagePublished({ topic: "play-rtdn", region: REGION, secrets: [signingKey], maxInstances: 5 }, async (event) => {
  const message = event.data.message.json as RtdnMessage;
  await getService().handleRtdn(message);
});
