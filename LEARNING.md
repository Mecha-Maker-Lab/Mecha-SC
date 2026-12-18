# تعلّم من OzTok

كل مفهوم مستخدم في المشروع، باختصار، ومكانه في الشيفرة.

| المفهوم | ما هو | أين تجده |
|---|---|---|
| **Composable** | دالة تصف جزءًا من الواجهة؛ Compose يعيد رسمه حين تتغير بياناته | `feature/*/…Screen.kt` |
| **ViewModel** | يحفظ حالة الشاشة ويبقى عند تدوير الهاتف | `HomeViewModel`, `SettingsViewModel` |
| **StateFlow / UiState** | تيار يحمل آخر حالة للشاشة؛ الشاشة تقرؤه بـ `collectAsStateWithLifecycle` | `uiState` في كل ViewModel |
| **onEvent** | مدخل واحد لكل أفعال المستخدم (تدفق باتجاه واحد) | `HomeEvent`, `SettingsEvent` |
| **SavedStateHandle** | يحفظ خطوة الإعداد الأولي إن قتل النظام التطبيق | `OnboardingViewModel` |
| **Hilt** | يُنشئ الكائنات ويمررها تلقائيًا (حقن الاعتماديات) | `@HiltViewModel`, `DataModule`, `AppModule` |
| **Dispatchers المحقونة** | خيوط التنفيذ تُمرَّر بدل كتابتها مباشرة، ليسهل الاختبار | `DispatchersModule`, `@IoDispatcher` |
| **Clean Architecture** | المنطق في `domain` بلا Android، والتنفيذ في `data` | `core/domain`, `core/data` |
| **Repository** | واجهة في المجال تخفي مصدر البيانات | `BalanceRepository`, `SettingsRepository` |
| **AppResult** | نتيجة مغلقة (نجاح/فشل بنوع خطأ) بدل رمي الاستثناءات بين الطبقات | `AppResult.kt` |
| **DataStore** | تخزين إعدادات صغير وآمن للخيوط | `DataStoreSettingsRepository`, `LedgerStore` |
| **WorkManager** | عمل مؤجل يعمل حين يتوفر الاتصال (المزامنة) | `SyncWorker` |
| **MediaSession** | الطريقة التي يستقبل بها تطبيق أزرار الوسائط من السيارة والسماعات | `ControlSessionService` |
| **AccessibilityService** | خدمة يفعّلها المستخدم؛ تقرأ التطبيق الظاهر وترسل إيماءات | `TikTokAccessibilityService`, `GesturePerformer` |
| **Foreground Service** | خدمة بإشعار ظاهر تبقى أثناء القيادة | `ControlSessionService` |
| **Navigation Compose (type-safe)** | التنقل بمسارات `@Serializable` بدل نصوص | `nav/Routes.kt`, `OzTokNavHost` |
| **SplashScreen API** | شاشة البداية الرسمية ثم الحركة المخصصة | `MainActivity`, `AnimatedSplash` |
| **Per-app language** | تبديل اللغة داخل التطبيق | `AppCompatDelegate.setApplicationLocales` في الإعدادات |
| **plurals** | صيغ العدد العربية الست | `res/values-ar/strings.xml` |
| **Play Billing** | الاشتراكات عبر Google Play | `PlayBillingRepository` |
| **Credential Manager** | تسجيل الدخول بحساب Google | `FirebaseAuthRepository` |
| **Cloud Functions** | شيفرة على الخادم يستدعيها التطبيق | `functions/src/index.ts` |
| **Firestore rules** | من يقرأ ويكتب ماذا في قاعدة البيانات | `firestore.rules` |
| **Remote Config** | قيم تتغير من لوحة Firebase بلا تحديث (الخطط والمكافأة) | `RemoteConfigPlanRepository` |
| **UMP** | نموذج موافقة الإعلانات (أوروبا) | `AdsManager.gatherConsent` |
| **R8** | يصغّر الشيفرة ويحذف السجلات من نسخة الإصدار | `app/proguard-rules.pro` |
| **Robolectric + Roborazzi** | تشغيل الواجهة على الحاسوب وتصويرها ومقارنة اللقطات | `app/src/test/.../ScreenshotTest.kt` |
| **Konsist** | اختبارات تفحص بنية الشيفرة نفسها | `konsist/` |
| **Kover / Pitest** | نسبة الشيفرة المختبرة، وقوة الاختبارات (الطفرات) | `core/domain/build.gradle.kts` |
