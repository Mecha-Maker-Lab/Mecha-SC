# Super Controller

**Super Controller** تطبيق أندرويد للتحكم والأتمتة من MMLab، ومعه المساعدة **ميكا**:

- **تحكّم بالتطبيقات** (الفيديوهات القصيرة، القراءة والمصحف، Google Slides وPowerPoint، المتصفحات) بأزرار Bluetooth وأزرار الصوت ولوحات المفاتيح وأذرع الألعاب، أو بالصوت، أو بحركات الهاتف، أو بإيماءات الرأس وإغماض العين.
- **أتمتة**: مشغّلات (وقت، شروق/غروب، Bluetooth، Wi-Fi، الشحن، البطارية، الإشعارات، المكالمات، NFC…) وإجراءات، وملفات قابلة للمشاركة بلا بيانات اعتماد.
- **البيت الذكي والأجهزة**: Hue وHome Assistant وMQTT وWake-on-LAN وأجهزة التلفاز وBLE وHID وIR، وSmartThings وTuya عبر الخادم.
- **ميكا**: لوحة أوامر صوتية ونصية، وفقاعة عائمة، ودور المساعد الافتراضي، وكلمة تنبيه «ميكا» بصوت المستخدم.
- **النموذج**: 20 رمزًا يوميًا مجانًا، وإعلانات مع استراحة كل 25 أمرًا، وإعلانات بمكافأة، وباقات رصيد واشتراكات (أساسي/متقدم/احترافي).
- 10 لغات (العربية، الإنجليزية، الفرنسية، الإسبانية، البرتغالية، التركية، الإندونيسية، الأردية، الصينية، اليابانية)، RTL كامل، فاتح وداكن (أسود خالص أو كحلي).

الحزمة: `com.mmlab.supercontroller` · minSdk 29 · targetSdk 37 · Kotlin + Jetpack Compose · الخادم Firebase (`server/`).

---

## 1. البنية باختصار

```
app/                  نقطة الدخول: التنقل، الإعلانات، الفوترة، ميكا، سجل الأعطال (نكهتا play وowner)
core/domain/          منطق خالص بلا Android: التحكم، الأتمتة، الإعلانات، الرصيد، قواعد ميكا، كلمة التنبيه
core/data/            Room وDataStore وTink والاستحقاقات الموقّعة
core/control/         Accessibility، MediaSession، الحركات، الرأس والعين، كلمة التنبيه، الخدمات الأمامية
core/automation/      تشغيل الأتمتة: المستقبِلات والمنبهات وتنفيذ الإجراءات
core/devices/         موصلات الأجهزة والمنصات
core/sync/            المزامنة الاختيارية مع Google Drive
designsystem/         هوية MMLab وميكا
feature/*             onboarding · home · automations · devices · store · settings · adbreak · headeye (عند الطلب)
server/               Firebase Functions + قواعد Firestore + الاختبارات
konsist/              اختبارات البنية والنصوص
```

التفاصيل والأسباب في [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)، والأمان في [`docs/SECURITY.md`](docs/SECURITY.md)، والخادم في [`docs/SERVER_SETUP.md`](docs/SERVER_SETUP.md) و[`docs/API.md`](docs/API.md).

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

---

## 3. Firebase (الخادم وCrashlytics وAnalytics)

يعمل التحكم والأتمتة والأجهزة المحلية بدون Firebase. الرصيد والمشتريات والمنصات السحابية تحتاج الخادم: اتبع [`docs/SERVER_SETUP.md`](docs/SERVER_SETUP.md) (خطة Blaze مع تنبيه ميزانية؛ كل خطوة قرارك).

1. في Firebase Console أضف تطبيق Android بالحزمة `com.mmlab.supercontroller` (وأضف `com.mmlab.supercontroller.owner` إن أردت بناء المالك).
2. نزّل `google-services.json` وضعه في `app/google-services.json` (مُستثنى من git). بدونه لا تُفعَّل إضافات Firebase.
3. Crashlytics وAnalytics لا يرسلان شيئًا من نسخ debug، والمستخدم يستطيع إيقافهما من الإعدادات.

---

## 4. البناء والاختبار

```bash
./gradlew :app:assemblePlayDebug
```
يبني نسخة التطوير في `app/build/outputs/apk/play/debug/app-play-debug.apk`.

```bash
./gradlew test verifyRoborazziPlayDebug detekt spotlessCheck :app:lintPlayDebug :app:lintOwnerDebug
```
كل الاختبارات وبوابات الجودة (نفس ما يشغّله CI).

```bash
./gradlew :app:recordRoborazziPlayDebug
```
يعيد تسجيل لقطات الشاشات المرجعية بعد تغيير مقصود في الواجهة.

```bash
cd server/functions && npm ci && npm test
```
يختبر الخادم والقواعد على محاكي Firestore (يحتاج Java 25).

---

## 5. التوقيع والأسرار

القيم تُقرأ من متغيرات البيئة أو من ملف `.env` في جذر المشروع (لا يُرفع إلى git أبدًا). أسماء الأسرار تبقى `OZTOK_*` كما هي في GitHub.
```bash
cp .env.example .env && chmod 600 .env
```
ينشئ ملف الأسرار المحلي بصلاحية قراءة لك وحدك. ضع فيه مسار مخزن مفاتيح الرفع الحالي وكلمة مروره.

```bash
./gradlew :app:bundlePlayRelease
```
يبني AAB موقّعًا في `app/build/outputs/bundle/playRelease/`، و`mapping.txt` في `app/build/outputs/mapping/playRelease/`.

### أسرار GitHub
الأوامر تقرأ من `.env` والملفات مباشرة ولا تطبع شيئًا (تحتاج `gh auth login`):
```bash
set -a && . ./.env && set +a
```
يحمّل قيم `.env` في الطرفية الحالية فقط دون عرضها.
```bash
base64 -w0 "$OZTOK_KEYSTORE_PATH" | gh secret set OZTOK_KEYSTORE_BASE64 -R Mecha-Maker-Lab/Mecha-SC
```
يرفع مخزن المفاتيح مُرمّزًا كسرّ مشفّر.
```bash
printf '%s' "$OZTOK_KEYSTORE_PASSWORD" | gh secret set OZTOK_KEYSTORE_PASSWORD -R Mecha-Maker-Lab/Mecha-SC
```
يرفع كلمة مرور المخزن دون أن تظهر.
```bash
gh secret set OZTOK_GOOGLE_SERVICES_JSON_BASE64 -R Mecha-Maker-Lab/Mecha-SC < app/google-services.json
```
يرفع ملف Firebase.
```bash
gh secret set OZTOK_PLAY_SERVICE_ACCOUNT_JSON -R Mecha-Maker-Lab/Mecha-SC < ~/Downloads/play-publisher.json
```
يرفع مفتاح حساب خدمة النشر في Play (غيّر المسار ثم احذف الملف).
```bash
for k in OZTOK_ADMOB_APP_ID OZTOK_ADMOB_BANNER_ID OZTOK_ADMOB_INTERSTITIAL_ID OZTOK_ADMOB_REWARDED_ID OZTOK_CONTACT_EMAIL SC_SERVER_URL SC_ENTITLEMENT_PUBLIC_KEY SC_GOOGLE_WEB_CLIENT_ID; do [ -n "${!k}" ] && printf '%s' "${!k}" | gh secret set "$k" -R Mecha-Maker-Lab/Mecha-SC; done
```
يرفع معرّفات AdMob وبريد التواصل وإعدادات الخادم من `.env` (الفارغ يُتخطّى).

اختياري: `SLACK_WEBHOOK_URL` لإشعار فشل CI في Slack.

### حساب خدمة Play (للنشر الآلي)
1. Google Cloud Console ← IAM ← Service accounts ← Create ← Keys ← Add key ← JSON.
2. Play Console ← Users and permissions ← Invite ← بريد حساب الخدمة ← لتطبيق Super Controller: *Release to testing tracks* و*Manage store presence*.

---

## 6. بناء المالك (owner)

نسخة خاصة بك (`com.mmlab.supercontroller.owner`) بلا إعلانات ولا حدود، تُبنى **يدويًا فقط** من GitHub Actions ← **Owner build** ← Run workflow. يرفض العمل إن كان المستودع عامًا، ولا يُرفع إلى Play أبدًا. الناتج APK شامل (فيه وحدة الرأس والعين) في إصدار GitHub خاص (مسودة). التفاصيل في [`store/release_guide.md`](store/release_guide.md).

---

## 7. التثبيت على هاتفك عبر Wi-Fi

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
adb install -r app/build/outputs/apk/play/debug/app-play-debug.apk
```
يثبّت التطبيق أو يحدّثه.

---

---

## 8. ملفات مهمة
- المتجر: [`store/`](store/) · الخصوصية: [`privacy_policy.md`](privacy_policy.md) و[`docs/privacy/supercontroller/index.html`](docs/privacy/supercontroller/index.html)
- إجابات Play Console: [`store/play_console_answers.md`](store/play_console_answers.md) · إعلان إمكانية الوصول: [`store/accessibility_declaration.md`](store/accessibility_declaration.md) · دليل الإصدار: [`store/release_guide.md`](store/release_guide.md)
- `docs/app-ads.txt` ← يُنقل إلى جذر `mecha-maker-lab.github.io`. صفحة الخصوصية تُنشر على `https://mecha-maker-lab.github.io/privacy/supercontroller/`.
- أدوات: `python3 tools/store_assets.py` (صور المتجر من لقطات `StoreScreenshotTest`)، `python3 tools/privacy_page.py`، `python3 tools/check_store.py`.
- [`LEARNING.md`](LEARNING.md) · [`CHANGELOG.md`](CHANGELOG.md) · [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) · [`docs/ERRORS.md`](docs/ERRORS.md)
