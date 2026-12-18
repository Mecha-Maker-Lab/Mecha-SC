// وحدة التطبيق: تجمع الوحدات، وتضيف شاشة البداية والتنقل والإعلانات وسجل الأعطال والتوقيع
import java.util.Properties

plugins {
    id("oztok.android.application")
    id("oztok.android.compose")
    id("oztok.hilt")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.oss.licenses)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.play.publisher)
}

// Firebase اختياري وقت البناء: لا نفعّل الإضافة إلا إن وُضع ملف google-services.json (لا يُرفع إلى git)
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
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
    namespace = "com.mmlab.oztok"

    defaultConfig {
        // معرّف الحزمة ثابت بعد الإصدار الأول ولا يتغير أبدًا
        applicationId = "com.mmlab.oztok"
        // في CI يأتي رقم الإصدار من رقم التشغيل حتى يزيد مع كل رفع إلى Play
        versionCode = System.getenv("OZTOK_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "1.0.0"
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBanner\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobInterstitial\"")
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"$admobRewarded\"")
        buildConfigField("boolean", "GUEST_MODE", "false")
        buildConfigField("String", "PRIVACY_URL", "\"https://mecha-maker-lab.github.io/privacy/oztok/\"")
        buildConfigField("String", "CONTACT_EMAIL", "\"${secret("OZTOK_CONTACT_EMAIL").orEmpty()}\"")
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

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val release = signingConfigs.getByName("release")
            if (release.storeFile != null) signingConfig = release
        }
        // نسخة المطوّر الشخصية للتجربة: مثل release لكن تسجيل الدخول اختياري ورصيد بلا حد دون حساب.
        // معرّف مختلف فتُثبَّت بجانب نسخة المتجر، ولا تُرفع إلى Play أبدًا.
        create("personal") {
            initWith(getByName("release"))
            applicationIdSuffix = ".personal"
            versionNameSuffix = "-personal"
            matchingFallbacks += "release"
            buildConfigField("boolean", "GUEST_MODE", "true")
        }
    }

    // لغتان فقط، ولا نقسّم اللغات في AAB حتى يعمل تبديل اللغة داخل التطبيق دون تنزيل
    androidResources {
        localeFilters += setOf("ar", "en")
    }
    bundle {
        language { enableSplit = false }
    }

    buildFeatures {
        buildConfig = true
    }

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
    implementation(project(":feature:subscription"))
    implementation(project(":feature:rewarded"))

    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)
    implementation(libs.work.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.play.ads)
    implementation(libs.ump)
    implementation(libs.play.review)
    implementation(libs.play.update)
    implementation(libs.oss.licenses)
    implementation(libs.profileinstaller)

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
