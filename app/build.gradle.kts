// وحدة التطبيق: تجمع الوحدات، وتضيف شاشة البداية والتنقل والإعلانات وسجل الأعطال والتوقيع
import java.util.Properties

plugins {
    id("supercontroller.android.application")
    id("supercontroller.android.compose")
    id("supercontroller.hilt")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.oss.licenses)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.play.publisher)
}

// Firebase اختياري وقت البناء (Crashlytics + Analytics فقط): لا نفعّل الإضافتين إلا إن وُضع ملف google-services.json (لا يُرفع إلى git)
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.crashlytics.get().pluginId)
}

// أسرار التوقيع: من متغيرات البيئة أولًا، ثم من ملف .env في جذر المشروع (لا يُرفع إلى git أبدًا)
val dotEnv: Map<String, String> = rootProject.file(".env").takeIf { it.exists() }?.let { f ->
    Properties().apply { f.inputStream().use { load(it) } }.entries.associate { (k, v) -> k.toString() to v.toString().trim().removeSurrounding("\"") }
} ?: emptyMap()

fun secret(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() } ?: dotEnv[name]?.takeIf { it.isNotBlank() }

// معرّفات AdMob: معرّفات الاختبار الرسمية من Google افتراضيًا حتى توضع المعرّفات الحقيقية في .env
val admobAppId = secret("OZTOK_ADMOB_APP_ID") ?: "ca-app-pub-3940256099942544~3347511713"
val admobBanner = secret("OZTOK_ADMOB_BANNER_ID") ?: "ca-app-pub-3940256099942544/9214589741"
val admobInterstitial = secret("OZTOK_ADMOB_INTERSTITIAL_ID") ?: "ca-app-pub-3940256099942544/1033173712"
val admobRewarded = secret("OZTOK_ADMOB_REWARDED_ID") ?: "ca-app-pub-3940256099942544/5224354917"

android {
    namespace = "com.mmlab.supercontroller"

    defaultConfig {
        // معرّف الحزمة ثابت بعد الإصدار الأول ولا يتغير أبدًا
        applicationId = "com.mmlab.supercontroller"
        // في CI يأتي رقم الإصدار من رقم التشغيل حتى يزيد مع كل رفع إلى Play
        versionCode = System.getenv("OZTOK_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "1.0.0"
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBanner\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobInterstitial\"")
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"$admobRewarded\"")
        // عنوان خادم Firebase Functions (ليس سرًا)؛ فارغ ⇒ التطبيق يعمل دون خادم بالمنحة المجانية فقط
        buildConfigField("String", "SERVER_URL", "\"${secret("SC_SERVER_URL").orEmpty()}\"")
        buildConfigField("String", "PRIVACY_URL", "\"https://mecha-maker-lab.github.io/privacy/supercontroller/\"")
        buildConfigField("String", "CONTACT_EMAIL", "\"${secret("OZTOK_CONTACT_EMAIL") ?: "osam4hyazea@gmail.com"}\"")
        // المفتاح العام لتوقيع الاستحقاقات (ليس سرًا)؛ فارغ ⇒ لا امتيازات مدفوعة تُقبل
        buildConfigField("String", "ENTITLEMENT_PUBLIC_KEY", "\"${secret("SC_ENTITLEMENT_PUBLIC_KEY").orEmpty()}\"")
        // معرّف عميل الويب في Google Cloud لربط الحساب (ليس سرًا)؛ فارغ ⇒ مزامنة Drive وحدها بلا ربط الرصيد
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${secret("SC_GOOGLE_WEB_CLIENT_ID").orEmpty()}\"")
        buildConfigField("String", "MORE_APPS_URL", "\"https://play.google.com/store/apps/dev?id=MMLab\"")
    }

    signingConfigs {
        create("release") {
            val path = secret("OZTOK_KEYSTORE_PATH")
            if (path != null && file(path).exists()) {
                storeFile = file(path)
                storePassword = secret("OZTOK_KEYSTORE_PASSWORD")
                keyAlias = secret("OZTOK_KEY_ALIAS") ?: "upload"
                keyPassword = secret("OZTOK_KEY_PASSWORD") ?: secret("OZTOK_KEYSTORE_PASSWORD")
                storeType = "PKCS12"
            }
        }
    }

    // نسختان: play للمتجر، وowner للمالك (كل الميزات مفتوحة، بلا إعلانات ولا شراء). كود الفتح في src/owner فقط
    flavorDimensions += "edition"
    productFlavors {
        create("play") {
            dimension = "edition"
        }
        create("owner") {
            dimension = "edition"
            applicationIdSuffix = ".owner"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val release = signingConfigs.getByName("release")
            if (release.storeFile != null) signingConfig = release
        }
    }

    // عشر لغات، ولا نقسّم اللغات في AAB حتى يعمل تبديل اللغة داخل التطبيق دون تنزيل
    androidResources {
        localeFilters += setOf("ar", "en", "fr", "es", "tr", "ur", "in", "pt", "zh", "ja")
    }
    bundle {
        language { enableSplit = false }
    }

    buildFeatures {
        buildConfig = true
    }

    // وحدات التنزيل عند الطلب (Play Feature Delivery)
    dynamicFeatures += setOf(":feature:headeye")

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin")
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:control"))
    implementation(project(":designsystem"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:home"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:adbreak"))
    implementation(project(":feature:automations"))
    implementation(project(":feature:store"))
    implementation(project(":feature:devices"))
    implementation(project(":core:automation"))
    implementation(project(":core:devices"))
    implementation(project(":core:sync"))

    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.ads)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)
    implementation(libs.ump)
    implementation(libs.play.review)
    implementation(libs.play.feature.delivery)
    implementation(libs.play.update)
    implementation(libs.oss.licenses)
    implementation(libs.profileinstaller)
    implementation(libs.compose.material3.navigation.suite)
    implementation(libs.kotlinx.coroutines.play.services)
    // الشراء والخادم في نسخة المتجر فقط؛ نسخة المالك لا تحملها
    "playImplementation"(libs.billing)
    "playImplementation"(libs.firebase.auth)
    "playImplementation"(libs.firebase.appcheck.playintegrity)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}

// النشر إلى مسار الاختبار الداخلي في Play عبر Gradle Play Publisher (في CI فقط).
// بيانات حساب الخدمة تأتي من متغير البيئة ANDROID_PUBLISHER_CREDENTIALS (سر GitHub)، وملفات المتجر
// تُنسخ من store/ إلى src/main/play بالسكربت tools/stage_play_listing.py قبل النشر.
play {
    track.set("internal")
    defaultToAppBundles.set(true)
    releaseStatus.set(com.github.triplet.gradle.androidpublisher.ReleaseStatus.COMPLETED)
}
