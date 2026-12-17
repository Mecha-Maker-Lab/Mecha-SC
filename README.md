# OzTok

**OzTok** يجعل أزرار السيارة (عبر Bluetooth) تتحكم في TikTok على الهاتف:

| الزر في السيارة | ما يحدث في TikTok |
|---|---|
| التالي (Next) | سحب للأعلى ← الفيديو التالي |
| السابق (Previous) | سحب للأسفل ← الفيديو السابق |
| تشغيل/إيقاف (Play/Pause) | نقرة في منتصف الشاشة |

- يعمل فقط مع جهاز Bluetooth السيارة الذي تختاره، وفقط حين يكون TikTok ظاهرًا على الشاشة.
- عنوان شاشة السيارة: «OzTok — {المتبقي} left»، أو «OzTok» في الخطط بلا حد.
- الرصيد على الخادم (Firebase). التالي والسابق يخصمان وحدة لكل ضغطة؛ التشغيل/الإيقاف مجاني.
- عند نفاد الرصيد يتوقف التمرير وتُفتح شاشة «مشاهدة إعلان مقابل N تمريرة» تلقائيًا.
- لغتان: العربية والإنجليزية حسب لغة الهاتف (مع خيار داخل التطبيق)، واتجاه RTL كامل.

الحزمة: `com.mmlab.oztok` · minSdk 29 · targetSdk 37 · Kotlin + Jetpack Compose.

---

## 1. البنية باختصار

```
app/                  نقطة الدخول: شاشة البداية، التنقل، الإعلانات، سجل الأعطال
core/domain/          منطق خالص: تحويل الأزرار، الرصيد، الخطط، التجديد (بلا Android)
core/data/            Firebase (الدخول، Firestore، Functions، Remote Config)، Play Billing، DataStore، WorkManager
core/control/         MediaSession + صوت صامت، خدمة Accessibility للإيماءات، مراقبة السيارة، الخدمة الأمامية
designsystem/         هوية MMLab: الألوان، الخط، البطاقات المبرشمة، Oz
feature/*             onboarding · home · settings · subscription · rewarded
functions/            Cloud Functions (TypeScript): الرصيد، التحقق من الاشتراكات، مكافآت AdMob (SSV)
konsist/              اختبارات البنية والنصوص
```

التفاصيل والأسباب في [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

---

## 2. التجهيز على Fedora

```bash
sudo dnf install java-21-openjdk-devel android-tools nodejs git
```
يثبّت JDK 21 وأداة adb وNode.js (لـ Cloud Functions) وgit.

ثبّت Android SDK (أسهل طريق: Android Studio من Flathub):
```bash
flatpak install flathub com.google.AndroidStudio
```
بعد فتحه مرة واحدة، أنشئ ملف `local.properties` في جذر المشروع:
```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
```
يخبر Gradle بمكان Android SDK.

---

## 3. Firebase (مطلوب للتشغيل الحقيقي)

بدون Firebase يُبنى التطبيق ويعمل، لكن الدخول بـ Google يعرض «غير مهيأ» ولا يوجد رصيد.

1. أنشئ مشروعًا في <https://console.firebase.google.com> (خطة **Blaze** لازمة لـ Cloud Functions).
2. أضف تطبيق Android بالحزمة `com.mmlab.oztok`، وأضف بصمة SHA-1 و SHA-256 لمفتاح الرفع ولمفتاح توقيع Google Play (من Play Console ← App integrity).
3. فعّل **Authentication ← Google**.
4. فعّل **Firestore** (الوضع الإنتاجي، منطقة `europe-west1` أو الأقرب لك).
5. نزّل `google-services.json` وضعه في `app/google-services.json` (مُستثنى من git).
6. انشر الخادم والقواعد والقالب:
```bash
npm install -g firebase-tools
```
يثبّت أداة Firebase.
```bash
firebase login && firebase use --add
```
يسجّل الدخول ويربط المجلد بمشروعك.
```bash
cd functions && npm ci && npm test && cd .. && firebase deploy --only functions,firestore:rules,remoteconfig
```
يختبر الخادم ثم ينشر الدوال وقواعد Firestore وقالب Remote Config.

7. **Play Developer API** (للتحقق من الاشتراكات): في Google Cloud لنفس المشروع فعّل *Google Play Android Developer API*، ثم في Play Console ← Users and permissions ادعُ حساب الخدمة `PROJECT_ID@appspot.gserviceaccount.com` بصلاحية *View financial data* و*Manage orders and subscriptions*.
8. **AdMob SSV**: في AdMob ← وحدة الإعلان بمكافأة ← Server-side verification ضع رابط الدالة `admobSsv` (يظهر بعد النشر، مثل `https://europe-west1-PROJECT_ID.cloudfunctions.net/admobSsv`).

### الخطط (Remote Config)
- `oztok_plans` (JSON): الخطط والحصص وفترات التجديد. `quota: null` = بلا حد، `productId: null` = الخطة المجانية.
- `oztok_reward_scrolls` (رقم): عدد التمريرات لكل إعلان بمكافأة.

القيم الافتراضية في [`remoteconfig.template.json`](remoteconfig.template.json): مجانية 50/أسبوع، Plus 1000/شهر، Unlimited بلا حد، والمكافأة 10.
معرّفات المنتجات في Play Console يجب أن تطابق `productId` (مثل `oztok_plus_monthly`).

---

## 4. البناء والاختبار

```bash
./gradlew :app:assembleDebug
```
يبني نسخة التطوير في `app/build/outputs/apk/debug/app-debug.apk`.

```bash
./gradlew test verifyRoborazziDebug :core:domain:koverVerify :core:domain:pitest detekt spotlessCheck :app:lintDebug
```
كل الاختبارات وبوابات الجودة (نفس ما يشغّله CI).

```bash
./gradlew :app:recordRoborazziDebug
```
يعيد تسجيل لقطات الشاشات المرجعية بعد تغيير مقصود في الواجهة.

---

## 5. التوقيع

القيم تُقرأ من متغيرات البيئة أو من ملف `.env` في جذر المشروع (لا يُرفع إلى git أبدًا). انسخ القالب:
```bash
cp .env.example .env && chmod 600 .env
```
ينشئ ملف الأسرار المحلي بصلاحية قراءة لك وحدك. ثم ضع فيه مسار مخزن المفاتيح وكلمة مروره.

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```
يبني APK وAAB موقّعين في `app/build/outputs/apk/release/` و`app/build/outputs/bundle/release/`. ملف `mapping.txt` في `app/build/outputs/mapping/release/`.

### أسرار GitHub للنشر الآلي
كل دمج في `main` يبني الحزمة ويرفعها مع ملفات `store/` إلى الاختبار الداخلي في Play (انظر [`store/release_guide.md`](store/release_guide.md)). الأوامر تقرأ القيم من `.env` والملفات مباشرة ولا تطبع شيئًا. يلزمها `gh`:
```bash
sudo dnf install -y gh && gh auth login
```
يثبّت أداة GitHub ويسجّل دخولك.
```bash
set -a && . ./.env && set +a
```
يحمّل قيم `.env` في الطرفية الحالية فقط دون عرضها.
```bash
base64 -w0 oztok-upload.p12 | gh secret set OZTOK_KEYSTORE_BASE64 -R Mecha-Maker-Lab/OzTok
```
يرفع مخزن المفاتيح مُرمّزًا كسرّ مشفّر.
```bash
printf '%s' "$OZTOK_KEYSTORE_PASSWORD" | gh secret set OZTOK_KEYSTORE_PASSWORD -R Mecha-Maker-Lab/OzTok
```
يرفع كلمة مرور المخزن دون أن تظهر.
```bash
base64 -w0 app/google-services.json | gh secret set OZTOK_GOOGLE_SERVICES_JSON_BASE64 -R Mecha-Maker-Lab/OzTok
```
يرفع ملف Firebase (بعد تنزيله في الخطوة 3).
```bash
gh secret set OZTOK_PLAY_SERVICE_ACCOUNT_JSON -R Mecha-Maker-Lab/OzTok < ~/Downloads/oztok-play-publisher.json
```
يرفع مفتاح حساب خدمة النشر في Play (انظر أدناه). غيّر المسار لمكان الملف عندك ثم احذف الملف.
```bash
for k in OZTOK_ADMOB_APP_ID OZTOK_ADMOB_BANNER_ID OZTOK_ADMOB_INTERSTITIAL_ID OZTOK_ADMOB_REWARDED_ID OZTOK_CONTACT_EMAIL; do printf '%s' "${!k}" | gh secret set "$k" -R Mecha-Maker-Lab/OzTok; done
```
يرفع معرّفات AdMob الحقيقية وبريد التواصل من `.env` (أضفها هناك أولًا).

### حساب خدمة Play (للنشر الآلي)
1. Google Cloud Console (نفس مشروع Firebase) ← IAM ← Service accounts ← Create باسم `oztok-play-publisher` ← Keys ← Add key ← JSON.
2. Play Console ← Users and permissions ← Invite new users ← بريد حساب الخدمة ← صلاحية التطبيق OzTok: *Release to testing tracks* و*Manage store presence*.

---

## 6. التثبيت على هاتفك عبر Wi-Fi

1. على الهاتف: الإعدادات ← حول الهاتف ← اضغط «رقم الإصدار» 7 مرات لتفعيل خيارات المطور.
2. خيارات المطور ← **تصحيح الأخطاء اللاسلكي** ← «إقران الجهاز برمز إقران».
3. على Fedora (الهاتف والحاسوب على نفس الشبكة):
```bash
adb pair IP:PORT
```
يقرن الحاسوب بالهاتف (أدخل رمز الإقران الظاهر على الهاتف).
```bash
adb connect IP:PORT
```
يتصل بالهاتف (المنفذ الظاهر في شاشة تصحيح الأخطاء اللاسلكي، غير منفذ الإقران).
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
يثبّت التطبيق أو يحدّثه.

---

## 7. تجربة الفكرة (Spike) وقياس زمن الاستجابة

لم يكن هناك هاتف حقيقي ولا محاكٍ (لا KVM) في بيئة البناء، لذلك **لم تُقَس النتائج بعد** على جهاز. الخطوات:

### أ. التحقق من استقبال الأزرار
1. ثبّت نسخة debug، وأكمل الإعداد الأولي (فعّل خدمة OzTok في إعدادات إمكانية الوصول، واختر السيارة).
2. الإعدادات ← **اختبار الأزرار** ← «بدء الاختبار»، ثم اضغط أزرار المقود/الشاشة: يظهر اسم الزر والإجراء.

### ب. قياس الزمن (الهدف: بدء الإيماءة خلال 150ms من وصول الزر)
```bash
adb logcat -s OzTokLatency
```
يعرض سطرًا لكل ضغطة: الزمن من حدث الزر (`KeyEvent.eventTime`) حتى استدعاء `dispatchGesture`.
السجل موجود في نسخة debug فقط (R8 يحذف كل السجلات من نسخة الإصدار).

افتح TikTok واضغط «التالي» 20 مرة على الأقل، ثم انسخ الأسطر وأرسلها لـ Claude لتعبئة الجدول:

| الجهاز | السيارة | الوسيط (ms) | p95 (ms) | أقصى (ms) | النتيجة |
|---|---|---|---|---|---|
| Galaxy S23 Ultra | — | قيد القياس | قيد القياس | قيد القياس | — |

### ملاحظات التصميم التي تخدم الزمن
- جلسة الوسائط نشطة (`STATE_PLAYING`) فقط و TikTok ظاهر، مع صوت صامت بلا طلب Audio Focus، فلا تُسرق أزرار التطبيقات الأخرى.
- الإيماءة تُرسل في نفس دورة الخيط الرئيسي التي وصل فيها الزر (`Dispatchers.Main.immediate` + `UNDISPATCHED`)؛ الخصم يحدث في الذاكرة ثم يُحفظ ويُزامن في الخلفية.
- لا تأخير ولا منع للضغطات السريعة؛ الضغط المطوّل يُحسب ضغطة واحدة.

---

## 8. ملفات مهمة
- المتجر: [`store/`](store/) · الخصوصية: [`privacy_policy.md`](privacy_policy.md) و[`docs/privacy/oztok/index.html`](docs/privacy/oztok/index.html)
- إجابات Play Console: [`store/play_console_answers.md`](store/play_console_answers.md) · دليل الإصدار: [`store/release_guide.md`](store/release_guide.md)
- `docs/app-ads.txt` ← يُنقل إلى جذر `mecha-maker-lab.github.io`. صفحة الخصوصية تُنشر على `https://mecha-maker-lab.github.io/privacy/oztok/`.
- أدوات: `python3 tools/store_assets.py` (يعيد توليد صور المتجر من لقطات `StoreScreenshotTest`)، `python3 tools/privacy_page.py`، `python3 tools/check_store.py`.
- [`LEARNING.md`](LEARNING.md) · [`CHANGELOG.md`](CHANGELOG.md) · [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md)
