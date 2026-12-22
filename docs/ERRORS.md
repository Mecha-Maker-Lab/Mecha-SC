# سجل الأخطاء — Mecha SM

كل خطأ مرّ به المشروع (منذ أن كان OzTok ثم Super Controller ثم Mecha 0) مع سببه الجذري وإصلاحه والاختبار أو الفحص الذي يمنع تكراره.
قبل أي تغيير: راجع هذا الملف وسجلات `docs/ERRORS.md` في مستودعات MMLab الأخرى.

| # | التاريخ | العَرَض | السبب الجذري | الإصلاح | الحارس (اختبار/فحص) |
|---|---|---|---|---|---|
| 1 | 2026-12 | فشل فحص لقطات الشاشة في CI | مراجع Roborazzi قديمة بعد تغيير شاشة | إعادة تسجيل المراجع في نفس المهمة عند تغيّر أي شاشة | `./gradlew verifyRoborazziPlayDebug` في `ci.yml` |
| 2 | 2026-12 | فشل OWASP Dependency-Check | AdMob يسحب `work-runtime` قديمًا وفيه `protobuf-javalite` بثغرات CVE-2022-3171 وCVE-2024-7254 | قاعدة `resolutionStrategy` ترفع `androidx.work` إلى إصدار الكتالوج | `dependencyCheckAnalyze` في `ci.yml` + القاعدة في `build.gradle.kts` |
| 3 | 2026-12 | فشل الإصدار بسبب سر Firebase | السر يحمل قيمة خاطئة (ليست JSON) | سير العمل يقبل JSON خامًا أو base64 ويتحقق بـ `jq` ويوقف البناء برسالة واضحة | خطوة «Restore secrets to files» في `release.yml` |
| 4 | 2026-12 | فشل الإصدار بخطأ «Tag number over 30» | سر مخزن المفاتيح (keystore) خاطئ أو فيه مسافات | فك base64 بعد حذف المسافات، ثم `keytool -list` قبل البناء | خطوة «Restore secrets to files» في `release.yml` |
| 5 | 2026-12 | `check_store.py` فشل في CI: «No module named PIL» | Pillow غير مثبت في خطوة CI | تثبيت Pillow في الخطوة نفسها | `pip install pillow` في `ci.yml` و`release.yml` |
| 6 | 2026-12 | Maven Central أعاد 429 (أو حجب التحويل إلى مرآته) عند تنزيل Robolectric | حدود المعدّل أو شبكة لا تسمح بمضيف التحويل | مرآة Google الرسمية لـ Maven Central (`maven-central.storage-download.googleapis.com`) عبر init script محلي، **بموافقة المالك فقط**، دون تعديل المشروع | موثّق في `README.md` (قسم «مشاكل البناء») |
| 7 | 2026-12 | محرر الأتمتة يقول «أضف جهازًا أولًا» حتى بعد إضافة أجهزة، فلا يمكن اختيار جهاز أو مشهد | نماذج المُشغِّل والإجراءات لم تُربط بمحور الأجهزة عند بنائه | `EditorViewModel` يقرأ الأجهزة والمشاهد من `DeviceHub` (إن وُجد)، والنماذج تختار منها | `EditorViewModelTest` |
| 8 | 2026-12 | بلا إذن الشبكة المحلية لا تُحدَّث حالة أي جهاز، حتى أجهزة الهاتف (الأشعة تحت الحمراء وBluetooth) | `refresh()` كان يتوقف كليًا إن وُجد أي اتصال محلي ولم يُمنح الإذن | تخطّي الاتصالات المحلية وحدها ومتابعة البقية | `DeviceHubTest.bluetoothDeviceShowsReadingsWithoutLocalNetwork` |
| 9 | 2026-12 | ميكا لا يسمع: يفتح الميكروفون ثم يفشل فورًا | طُلب التعرّف على الجهاز (`createOnDeviceSpeechRecognizer`) دون حزمة العربية، والخطأ لم يكن له بديل | الاستماع على الجهاز أولًا، فإن تعذّر ننتقل وحدنا إلى خدمة الكلام في الهاتف (قد تستخدم الإنترنت) ونخبر المستخدم | المنطق في `MikaEar.kt`؛ يُجرّب على هاتف حقيقي قبل كل إصدار |
| 10 | 2026-12 | ميكا لا ينطق | `setLanguage` أعاد «غير مدعوم» وتجاهلته الشيفرة، فصمت المحرّك بلا رسالة | `Speaker` يعيد سببًا واضحًا (`NO_ENGINE` أو `NO_LANGUAGE`)، والإعدادات تعرض زر تنزيل الصوت، و«جرّب الصوت» | `ActionExecutorTest.speakPlaysTheLineTheEngineRendered` و`speakFailsWhenTheLanguageIsMissingOrNothingWasRendered` |
| 11 | 2026-12 | مفتاح «تقارير الأعطال وإحصاءات الاستخدام» لا يوقف الإرسال (Mecha 0) | الإعداد يُحفظ لكن `Telemetry` لا يقرؤه | `Telemetry` يتابع الإعداد ويطبّقه على Crashlytics وAnalytics عند الفتح ومع كل تغيير | مراجعة: كل مفتاح في الإعدادات له قارئ غير الشاشة |
| 12 | 2026-12 | نص قديم يظهر بدل الجديد بعد نقل النصوص بين الوحدات | مفتاحان بالاسم نفسه في وحدتين؛ دمج الموارد يختار واحدًا بصمت | حذف المفاتيح غير المستخدمة من كل وحدة | `StringsTest`: لا مفتاح مكررًا بين الوحدات |
