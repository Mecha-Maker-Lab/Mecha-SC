# تشغيل الخادم (خطوات المالك)

كل خطوة هنا قرارك أنت، لأنها تنشئ موارد في حسابك. لا شيء منها يُنفَّذ تلقائيًا.
التكلفة المتوقعة لعدد قليل من المستخدمين: قريبة من صفر، داخل الحصة المجانية لخطة Blaze.

## 1. المشروع

1. افتح Firebase Console وأنشئ مشروعًا (أو استخدم مشروعك الحالي).
2. حوّل المشروع إلى خطة **Blaze**، فهي مطلوبة لدوال الجيل الثاني وSecret Manager.
3. ضع **تنبيه ميزانية** بقيمة 5$ من Google Cloud Console: Billing ← Budgets & alerts.
4. فعّل **Authentication ← Anonymous**.
5. أنشئ **Firestore** في المنطقة `me-central2`.

ثبّت الأدوات على Fedora:

```bash
sudo dnf install -y nodejs npm java-25-openjdk
```

```bash
npm install -g firebase-tools
```

```bash
firebase login
```

## 2. مفتاح التوقيع

```bash
cd server/functions && npm ci && npm run build && npm run keygen
```

- يكتب الأمر البذرة الخاصة في `signing-key.local`. هذا الملف محذوف من git، فلا ترفعه ولا تشاركه.
- ويطبع المفتاح العام. ضعه في GitHub secret باسم `SC_ENTITLEMENT_PUBLIC_KEY`.

```bash
firebase functions:secrets:set ENTITLEMENT_SIGNING_KEY --data-file signing-key.local
```

```bash
shred -u signing-key.local
```

## 3. النشر

```bash
cd server && firebase use --add && firebase deploy --only functions,firestore
```

- عنوان الدالة `api` الذي يظهر بعد النشر هو قيمة GitHub secret `SC_SERVER_URL`.
- مثال على شكله: `https://me-central2-<project>.cloudfunctions.net/api`

## 4. Google Play

1. فعّل **Google Play Android Developer API** في Google Cloud Console.
2. في Play Console، افتح Users and permissions، وادعُ حساب الخدمة الافتراضي للدوال (`<project-number>-compute@developer.gserviceaccount.com`).
3. امنحه صلاحية **View financial data** وصلاحية **Manage orders and subscriptions**.
4. أنشئ موضوع Pub/Sub باسم `play-rtdn`:

```bash
gcloud pubsub topics create play-rtdn
```

```bash
gcloud pubsub topics add-iam-policy-binding play-rtdn --member=serviceAccount:google-play-developer-notifications@system.gserviceaccount.com --role=roles/pubsub.publisher
```

5. في Play Console، افتح Monetization setup ← Real-time developer notifications، وضع اسم الموضوع الكامل `projects/<project>/topics/play-rtdn`.

## 5. App Check

1. سجّل التطبيق في **App Check** بمزوّد **Play Integrity**.
2. أضف بصمة SHA-256 لمفتاح الرفع ومفتاح Play App Signing.
3. بعد التأكد من أن الطلبات تصل سليمة، اضغط **Enforce** لـ Cloud Functions.

## 6. AdMob SSV

في كل وحدة إعلانات بمكافأة: Server-side verification ← Callback URL = `<SC_SERVER_URL>/v1/rewards/ssv`.

## 7. TTL (تنظيف تلقائي)

افتح Firestore ← TTL، وأضف سياسة على الحقل `expireAt` لكل مجموعة من هذه المجموعات:
`leases`، `spends`، `rewards`، `ratelimits`.

## 8. القيم البعيدة (اختياري)

لتغيير قيمة دون تحديث التطبيق، أنشئ المستند `config/app` في Firestore.
- مثال: `{"dailyFreeTokens": 25}`
- المفاتيح المقبولة هي حقول `AppConfig` في `server/functions/src/config.ts`. أي مفتاح آخر يُتجاهل.

## الاختبار محليًا

```bash
cd server/functions && npm test
```

- الأمر لا يحتاج أي مشروع حقيقي: يشغّل محاكي Firestore بمشروع `demo-super-controller`.
- يحتاج Java 25 أو أحدث.
