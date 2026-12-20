# OzTok

**OzTok** يجعل أزرار السيارة (عبر Bluetooth) تتحكم في TikTok على الهاتف:

| الزر في السيارة | ما يحدث في TikTok |
|---|---|
| التالي (Next) | سحب للأعلى ← الفيديو التالي |
| السابق (Previous) | سحب للأسفل ← الفيديو السابق |
| تشغيل/إيقاف (Play/Pause) | نقرة في منتصف الشاشة |

- يعمل فقط مع جهاز Bluetooth السيارة الذي تختاره، وفقط حين يكون TikTok ظاهرًا على الشاشة.
- مجاني بالكامل، يعتمد على الإعلانات فقط: لا حساب ولا رصيد ولا اشتراك.
- إعلان إجباري بعد **50** تمريرة، ثم بعد **30**، ثم 50، وهكذا بالتناوب. التالي والسابق يُحتسبان؛ التشغيل/الإيقاف لا يُحتسب. لا إعلانات في الجلسة الأولى.
- عند حلول الإعلان يتوقف التمرير وتُفتح شاشة «استراحة إعلانية» في OzTok؛ نقرة على «مشاهدة الإعلان والمتابعة» تعرض الإعلان، ثم يعود المستخدم إلى TikTok تلقائيًا. الإعلان لا يُعرض فوق TikTok مباشرة. إن تعذّر الإعلان (لا إنترنت مثلًا) تكتمل الاستراحة دون إعلان.
- عنوان شاشة السيارة: «OzTok — إعلان بعد N تمريرة».
- العدّاد محفوظ على الجهاز، فلا يُصفَّر بإغلاق التطبيق أو بمسح الإعدادات.
- لغتان: العربية والإنجليزية حسب لغة الهاتف (مع خيار داخل التطبيق)، واتجاه RTL كامل.

الحزمة: `com.mmlab.supercontroller` · minSdk 29 · targetSdk 37 · Kotlin + Jetpack Compose.

---

## 1. البنية باختصار

```
app/                  نقطة الدخول: شاشة البداية، التنقل، الإعلانات، سجل الأعطال
core/domain/          منطق خالص: تحويل الأزرار، وجدول الإعلانات 50/30 (بلا Android)
core/data/            DataStore: الإعدادات وعدّاد الإعلانات
core/control/         MediaSession + صوت صامت، خدمة Accessibility للإيماءات، مراقبة السيارة، الخدمة الأمامية
designsystem/         هوية MMLab: الألوان، الخط، البطاقات المبرشمة، Oz
feature/*             onboarding · home · settings · adbreak
konsist/              اختبارات البنية والنصوص
```

التفاصيل والأسباب في [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

---

## 2. التجهيز على Fedora

```bash
sudo dnf install java-21-openjdk-devel android-tools git
```
يثبّت JDK 21 وأداة adb وgit.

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

## 3. Firebase (اختياري: Crashlytics + Analytics)

يعمل التطبيق كاملًا بدون Firebase. مع Firebase تصلك تقارير الأعطال (Crashlytics) وإحصاءات بسيطة (أسماء الشاشات فقط، بلا بيانات شخصية). الخطة المجانية **Spark** تكفي، ولا حاجة لـ Blaze.

كل الخطوات من لوحة التحكم <https://console.firebase.google.com>:
1. في مشروعك اضغط **Add app** ← Android، واكتب الحزمة `com.mmlab.supercontroller` (لا حاجة لبصمة SHA-1).
2. نزّل `google-services.json` وضعه في `app/google-services.json` (مُستثنى من git)، ثم أعد البناء. بدون الملف لا تُفعَّل إضافات Firebase أصلًا.
3. افتح **Crashlytics** من القائمة؛ يظهر أول تقرير بعد تشغيل نسخة **release** (نسخ debug لا ترسل شيئًا كي لا تختلط بيانات الاختبار).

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
gh secret set OZTOK_GOOGLE_SERVICES_JSON_BASE64 -R Mecha-Maker-Lab/OzTok < app/google-services.json
```
يرفع ملف Firebase (بعد تنزيله في القسم 3) كي تتضمن نسخ CI تقارير الأعطال. أو من المتصفح: Settings ← Secrets and variables ← Actions، والصق محتوى الملف كما هو (يُقبل أيضًا مرمّزًا بـ base64).
```bash
gh secret set OZTOK_PLAY_SERVICE_ACCOUNT_JSON -R Mecha-Maker-Lab/OzTok < ~/Downloads/oztok-play-publisher.json
```
يرفع مفتاح حساب خدمة النشر في Play (انظر أدناه). غيّر المسار لمكان الملف عندك ثم احذف الملف.
```bash
for k in OZTOK_ADMOB_APP_ID OZTOK_ADMOB_BANNER_ID OZTOK_ADMOB_INTERSTITIAL_ID OZTOK_CONTACT_EMAIL; do printf '%s' "${!k}" | gh secret set "$k" -R Mecha-Maker-Lab/OzTok; done
```
يرفع معرّفات AdMob الحقيقية وبريد التواصل من `.env` (أضفها هناك أولًا).

### حساب خدمة Play (للنشر الآلي)
1. Google Cloud Console ← IAM ← Service accounts ← Create باسم `oztok-play-publisher` ← Keys ← Add key ← JSON.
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
adb logcat -s ControlLatency
```
يعرض سطرًا لكل ضغطة: الزمن من حدث الزر (`KeyEvent.eventTime`) حتى استدعاء `dispatchGesture`.
السجل موجود في نسخة debug فقط (R8 يحذف كل السجلات من نسخة الإصدار).

افتح TikTok واضغط «التالي» 20 مرة على الأقل، ثم انسخ الأسطر وأرسلها لـ Claude لتعبئة الجدول:

| الجهاز | السيارة | الوسيط (ms) | p95 (ms) | أقصى (ms) | النتيجة |
|---|---|---|---|---|---|
| Galaxy S23 Ultra | — | قيد القياس | قيد القياس | قيد القياس | — |

### ملاحظات التصميم التي تخدم الزمن
- جلسة الوسائط نشطة (`STATE_PLAYING`) فقط و TikTok ظاهر، مع صوت صامت بلا طلب Audio Focus، فلا تُسرق أزرار التطبيقات الأخرى.
- الإيماءة تُرسل في نفس دورة الخيط الرئيسي التي وصل فيها الزر (`Dispatchers.Main.immediate` + `UNDISPATCHED`)؛ عدّاد الإعلانات يُحدَّث في الذاكرة ثم يُحفظ في الخلفية.
- لا تأخير ولا منع للضغطات السريعة؛ الضغط المطوّل يُحسب ضغطة واحدة.

---

## 8. ملفات مهمة
- المتجر: [`store/`](store/) · الخصوصية: [`privacy_policy.md`](privacy_policy.md) و[`docs/privacy/supercontroller/index.html`](docs/privacy/supercontroller/index.html)
- إجابات Play Console: [`store/play_console_answers.md`](store/play_console_answers.md) · دليل الإصدار: [`store/release_guide.md`](store/release_guide.md)
- `docs/app-ads.txt` ← يُنقل إلى جذر `mecha-maker-lab.github.io`. صفحة الخصوصية تُنشر على `https://mecha-maker-lab.github.io/privacy/supercontroller/`.
- أدوات: `python3 tools/store_assets.py` (يعيد توليد صور المتجر من لقطات `StoreScreenshotTest`)، `python3 tools/privacy_page.py`، `python3 tools/check_store.py`.
- [`LEARNING.md`](LEARNING.md) · [`CHANGELOG.md`](CHANGELOG.md) · [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md)
