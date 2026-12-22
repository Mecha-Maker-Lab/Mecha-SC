# Mecha SM

**Mecha SM** تطبيق أندرويد من MMLab هدفه واحد: التحكم في تطبيقات السوشال ميديا دون لمس الشاشة.

- **التطبيقات:** TikTok وInstagram (Reels) وYouTube (Shorts) وX وFacebook (Reels) وSnapchat (Spotlight) وThreads. لكل تطبيق بطاقة وزر «تشغيل».
- **طرق التحكم:** أزرار الصوت في الهاتف، وسماعات وريموتات Bluetooth، والتمرير التلقائي، والصوت (كلمات يسجّلها المستخدم وتُفهم على الهاتف).
- **الأزرار:** ضغطة = التالي، ضغطتان = إعجاب، ثلاث = السابق، مطوّلة = تشغيل/إيقاف. وكلها قابلة للتغيير.
- **الرصيد:** 25 أمرًا، وعند الصفر استراحة إعلانية قصيرة تعيدها. ومن يريد أكثر يشاهد إعلانًا من الرئيسية (+50 كل مرة). لا مشتريات ولا حساب ولا خادم.
- 10 لغات (العربية، الإنجليزية، الفرنسية، الإسبانية، البرتغالية، التركية، الإندونيسية، الأردية، الصينية، اليابانية)، RTL كامل، فاتح وداكن.

الحزمة: `com.mmlab.mechasm` · minSdk 29 · targetSdk 37 · Kotlin + Jetpack Compose.

> المشروع السابق Mecha 0 (البيت الذكي والأتمتة وميكا) محفوظ كاملًا في فرع `mecha-0`.

---

## 1. البنية باختصار

```
app/             نقطة الدخول: التنقل، الإعلانات، الصلاحيات، سجل الأعطال (نكهتا play وowner)
core/domain/     منطق خالص بلا Android: الضغطات، الأوامر، التطبيقات المدعومة، الرصيد، مطابقة الكلمات
core/data/       DataStore: الإعدادات وعمل الأزرار والرصيد
core/control/    خدمة Accessibility، أزرار Bluetooth، التمرير التلقائي، الاستماع، ومنطقة التجربة
designsystem/    هوية MMLab
feature/*        onboarding · home · settings · adbreak
konsist/         اختبارات البنية والنصوص
```

التفاصيل والأسباب في [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)، والأمان في [`docs/SECURITY.md`](docs/SECURITY.md).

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

## 3. Firebase (اختياري: Crashlytics وAnalytics)

التطبيق يعمل كاملًا بدون Firebase ولا يحتاج أي خادم.

1. في Firebase Console أضف تطبيق Android بالحزمة `com.mmlab.mechasm`.
2. نزّل `google-services.json` وضعه في `app/google-services.json` (مُستثنى من git). بدونه لا تُفعَّل إضافات Firebase.
3. لا يُرسل شيء من نسخ debug، والمستخدم يوقف التقارير من الإعدادات ← الخصوصية.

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
for k in OZTOK_ADMOB_APP_ID OZTOK_ADMOB_INTERSTITIAL_ID OZTOK_ADMOB_REWARDED_ID OZTOK_CONTACT_EMAIL; do [ -n "${!k}" ] && printf '%s' "${!k}" | gh secret set "$k" -R Mecha-Maker-Lab/Mecha-SC; done
```
يرفع معرّفات AdMob وبريد التواصل من `.env` (الفارغ يُتخطّى).

اختياري: `SLACK_WEBHOOK_URL` لإشعار فشل CI في Slack.

### حساب خدمة Play (للنشر الآلي)
1. Google Cloud Console ← IAM ← Service accounts ← Create ← Keys ← Add key ← JSON.
2. Play Console ← Users and permissions ← Invite ← بريد حساب الخدمة ← لتطبيق Mecha SM: *Release to testing tracks* و*Manage store presence*.

---

## 6. بناء المالك (owner)

نسخة خاصة بك (`com.mmlab.mechasm.owner`) بلا إعلانات ولا حدود، تُبنى **يدويًا فقط** من GitHub Actions ← **Owner build** ← Run workflow. يرفض العمل إن كان المستودع عامًا، ولا يُرفع إلى Play أبدًا. الناتج APK شامل في إصدار GitHub خاص (مسودة). التفاصيل في [`store/release_guide.md`](store/release_guide.md).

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

## 8. ملفات مهمة
- المتجر: [`store/`](store/) · الخصوصية: [`privacy_policy.md`](privacy_policy.md) و[`docs/privacy/mechasm/index.html`](docs/privacy/mechasm/index.html)
- إجابات Play Console: [`store/play_console_answers.md`](store/play_console_answers.md) · إعلان إمكانية الوصول: [`store/accessibility_declaration.md`](store/accessibility_declaration.md) · دليل الإصدار: [`store/release_guide.md`](store/release_guide.md)
- `docs/app-ads.txt` ← يُنقل إلى جذر `mecha-maker-lab.github.io`. صفحة الخصوصية تُنشر على `https://mecha-maker-lab.github.io/privacy/mechasm/`.
- أدوات: `python3 tools/store_assets.py` (صور المتجر من لقطات `StoreScreenshotTest`)، `python3 tools/privacy_page.py`، `python3 tools/check_store.py`.
- [`LEARNING.md`](LEARNING.md) · [`CHANGELOG.md`](CHANGELOG.md) · [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) · [`docs/ERRORS.md`](docs/ERRORS.md)
