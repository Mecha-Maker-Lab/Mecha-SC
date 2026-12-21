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

السر `CLOUD_CREDENTIALS` مطلوب للنشر. إن لم تستخدم المنصات السحابية الآن، ضع فيه `{}`، فتختفي المنصات من التطبيق:

```bash
printf '{}' | firebase functions:secrets:set CLOUD_CREDENTIALS --data-file -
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
`leases`، `spends`، `rewards`، `ratelimits`، `cloudStates`.

## 8. القيم البعيدة (اختياري)

لتغيير قيمة دون تحديث التطبيق، أنشئ المستند `config/app` في Firestore.
- مثال: `{"dailyFreeTokens": 25}`
- المفاتيح المقبولة هي حقول `AppConfig` في `server/functions/src/config.ts`. أي مفتاح آخر يُتجاهل.

## 9. ربط حساب Google ومزامنة Drive

الربط والمزامنة اختياريان دائمًا. التطبيق يعمل كاملًا بدونهما.

1. Firebase Console ← Authentication ← Sign-in method: فعّل **Google** (مع Anonymous المفعّل سابقًا).
2. Google Cloud Console للمشروع نفسه ← APIs & Services: فعّل **Google Drive API**.
3. OAuth consent screen:
   - النوع External، واسم التطبيق Super Controller، وبريد الدعم.
   - رابط سياسة الخصوصية: `https://mecha-maker-lab.github.io/privacy/supercontroller/`
   - النطاق الوحيد: `https://www.googleapis.com/auth/drive.appdata` (مجلد بيانات التطبيق المخفي فقط، لا يرى ملفات المستخدم).
   - انشر الشاشة (In production).
4. Credentials ← Create credentials ← OAuth client ID ← **Android**:
   - الحزمة `com.mmlab.supercontroller` وبصمة SHA-1 لمفتاح Play App Signing.
   - عميل ثانٍ بالحزمة نفسها وبصمة SHA-1 لمفتاح الرفع.
   - لنسخة المالك: عميل بالحزمة `com.mmlab.supercontroller.owner` وبصمة مفتاح الرفع.
5. انسخ **Client ID** لعميل الويب الذي أنشأه Firebase تلقائيًا (Web client (auto created by Google Service)).
   ضعه في GitHub secret باسم `SC_GOOGLE_WEB_CLIENT_ID` وفي `.env` محليًا. ليس سرًا، لكنه يبقى خارج الكود.
6. نقل التثبيت: إن سجّل المستخدم بحساب Google مرتبط سابقًا (إعادة تثبيت أو هاتف جديد)، يقبل الخادم نقل معرّف التثبيت إلى هذا الحساب، ولا يقبله أبدًا لمستخدم مجهول.

### اختبار يدوي واحد بحساب حقيقي قبل الإصدار

1. على هاتف أ: الإعدادات ← اربط حساب Google ← وافق. أنشئ أتمتة وغيّر المظهر، ثم «زامن الآن».
2. على هاتف ب (أو بعد إعادة التثبيت): اربط الحساب نفسه. تظهر الأتمتة والمظهر خلال دقيقة، ويعود رصيد الرموز.
3. عدّل اسم الأتمتة على أ ومفتاحها على ب، ثم زامن الاثنين: يبقى التعديلان معًا.
4. من myaccount.google.com ← Security ← Third-party access: أزل وصول التطبيق. على الهاتف «زامن الآن»:
   تظهر رسالة وزر «أعد الربط»، والبيانات المحلية سليمة.

## 10. المنصات السحابية: SmartThings وTuya (اختياري)

يبادل الخادم رموز الدخول ويحفظها مشفّرة. أسرار المنصات لا تدخل التطبيق ولا المستودع.
عنوان العودة (Redirect URL) لكل منصة هو: `<SC_SERVER_URL>/v1/cloud/callback`

1. **مفتاح التشفير:** 32 بايت عشوائية، تُولَّد مرة واحدة ولا تتغير، وإلا يلزم إعادة ربط كل المستخدمين:

```bash
openssl rand -base64 32
```

2. **SmartThings:** ثبّت SmartThings CLI، ثم أنشئ تطبيق OAuth-In:

```bash
smartthings apps:create
```

   - اختر النوع OAuth-In App، وضع عنوان العودة أعلاه.
   - النطاقات: `r:devices:*`، `x:devices:*`، `r:scenes:*`، `x:scenes:*`، `r:locations:*`.
   - انسخ Client ID وClient Secret (يظهر السر مرة واحدة).
3. **Tuya:** في Tuya IoT Platform أنشئ مشروع Cloud من نوع Smart Home، واختر مركز البيانات الأقرب لمستخدميك.
   - انسخ Access ID وAccess Secret وعنوان API لمركز البيانات (مثل `https://openapi.tuyaeu.com`).
   - فعّل تفويض OAuth للمستخدمين، وضع عنوان العودة أعلاه، وانسخ رابط صفحة التفويض كما تعرضه المنصة.
4. **اكتب الملف** `cloud.local` (محذوف من git بقاعدة `*.local`). احذف أي منصة لا تستخدمها:

```json
{
  "tokenKey": "<ناتج الخطوة 1>",
  "smartthings": { "clientId": "<...>", "clientSecret": "<...>" },
  "tuya": { "clientId": "<...>", "clientSecret": "<...>", "host": "https://openapi.tuyaeu.com", "authUrl": "<رابط صفحة التفويض>" }
}
```

```bash
firebase functions:secrets:set CLOUD_CREDENTIALS --data-file cloud.local && shred -u cloud.local
```

```bash
cd server && firebase deploy --only functions
```

5. **اختبر بحساب حقيقي:** التطبيق ← الأجهزة ← أضف ← SmartThings أو Tuya ← سجّل الدخول. تظهر أجهزتك خلال ثوانٍ.
   - رابط تبادل Tuya لم يُختبر بحساب حقيقي بعد، فهذه الخطوة ضرورية قبل الإصدار.

**Google Home:** لا تكامل مباشر، لأن الـ SDK الرسمي ما زال تجريبيًا. أجهزة Matter تعمل عبر Home Assistant أو SmartThings.
**Alexa:** لا توجد واجهة رسمية للتحكم من تطبيقات أخرى. يمكن استخدام جهاز Webhook مع خدمة وسيطة تشغّل روتين Alexa.

## الاختبار محليًا

```bash
cd server/functions && npm test
```

- الأمر لا يحتاج أي مشروع حقيقي: يشغّل محاكي Firestore بمشروع `demo-super-controller`.
- يحتاج Java 25 أو أحدث.
