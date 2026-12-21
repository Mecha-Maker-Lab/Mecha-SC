# Third-Party Notices — إشعارات المكونات الخارجية

Super Controller includes the following third-party components, used under the licenses listed. Full texts:
Apache 2.0 at https://www.apache.org/licenses/LICENSE-2.0, SIL OFL 1.1 at https://openfontlicense.org.
The in-app "Open-source licenses" screen lists every shipped library.

## Shipped in the app — مضمّنة في التطبيق

| Component | Version | License |
|---|---|---|
| Kotlin stdlib, kotlinx.coroutines, kotlinx.serialization (JetBrains) | 2.5.0 / 1.11.0 / 1.13.0 | Apache 2.0 |
| AndroidX: Core, AppCompat, Activity, Lifecycle, Navigation, DataStore, SplashScreen, Profile Installer, Hilt extensions | see `gradle/libs.versions.toml` | Apache 2.0 |
| Jetpack Compose (BOM 2026.12.00) incl. Material 3 | 2026.12.00 | Apache 2.0 |
| Dagger / Hilt (Google) | 2.61 | Apache 2.0 |
| Google Mobile Ads SDK (play-services-ads) | 25.6.0 | Google APIs Terms of Service / Android SDK License |
| User Messaging Platform (UMP) | 4.0.0 | Google APIs Terms of Service |
| Google Play In-App Review / In-App Updates | 2.0.2 / 2.1.0 | Play Core Software Development Kit Terms of Service |
| Google Play services OSS Licenses | 17.5.3 | Apache 2.0 |
| Firebase Crashlytics, Analytics (BOM) | 35.3.0 | Apache 2.0 / Firebase Terms of Service |
| IBM Plex Sans Arabic, IBM Plex Mono (fonts, © IBM Corp.) | 1.x | SIL Open Font License 1.1 |
| Material Symbols Rounded (icons, © Google) | — | Apache 2.0 |
| MediaPipe Tasks Vision (Google) — head and eye module only, downloaded on demand | 1.5.0 | Apache 2.0 |
| MediaPipe Face Landmarker model `face_landmarker.task` (float16, v1) | 1 | Apache 2.0 |
| CameraX (AndroidX) — head and eye module only | 1.7.0 | Apache 2.0 |
| Play Feature Delivery (Google) | 2.1.0 | Play Core SDK Terms of Service |
| Infrared remote codes from Flipper-IRDB (`core/devices/src/main/assets/ir/codes.json`) | commit `677dcea` | CC0 1.0 Universal |

### Infrared codes — أكواد الأشعة تحت الحمراء

The bundled infrared codes come from Flipper-IRDB (https://github.com/Lucaslhm/Flipper-IRDB),
dedicated to the public domain under CC0 1.0 Universal (https://creativecommons.org/publicdomain/zero/1.0/).
That project's CC0 dedication covers only files added after commit `2319685`, so only files created after
it, with no earlier history, are included. `tools/ir/build_ir_db.py` selects them from the git history
and rebuilds the file. Signals are converted to pulses in the app from the published protocol timings.
The irdb database (probonopd/irdb) is not used: its license requires terms the project has not agreed to.

الأكواد من Flipper-IRDB بترخيص CC0، ونأخذ فقط الملفات التي أُنشئت بعد التزام الترخيص 2319685.

## Development and testing only — للتطوير والاختبار فقط

| Component | Version | License |
|---|---|---|
| Android Gradle Plugin, KSP | 9.5.3 / 2.3.15 | Apache 2.0 |
| JUnit 4 | 4.13.2 | Eclipse Public License 1.0 |
| Truth (Google), Turbine (Cash App) | 1.4.5 / 1.2.1 | Apache 2.0 |
| Robolectric | 4.18.1 | MIT |
| Roborazzi | 1.82.0 | Apache 2.0 |
| Kover, Konsist | 0.9.11 / 0.18.1 | Apache 2.0 |
| Detekt, Spotless, ktlint | 1.23.8 / 8.12.0 / 1.8.0 | Apache 2.0 / Apache 2.0 / MIT |
| Pitest Gradle plugin | 1.19.0 | Apache 2.0 |
| OWASP Dependency-Check | 13.1.0 | Apache 2.0 |
