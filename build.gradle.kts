// ملف البناء الجذري: نعلن الإضافات دون تطبيقها، ونطبّق أدوات الجودة على كل الوحدات
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.dynamic.feature) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.crashlytics) apply false
    alias(libs.plugins.oss.licenses) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.pitest) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
    alias(libs.plugins.dependency.check)
}

// Detekt وSpotless (ktlint) على كل وحدة Kotlin
subprojects {
    apply(plugin = rootProject.libs.plugins.detekt.get().pluginId)
    apply(plugin = rootProject.libs.plugins.spotless.get().pluginId)

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        parallel = true
    }
    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        kotlin {
            target("src/**/*.kt")
            ktlint(rootProject.libs.versions.ktlint.get()).editorConfigOverride(
                mapOf("ktlint_standard_function-naming" to "disabled", "max_line_length" to "160"),
            )
        }
        kotlinGradle {
            target("*.gradle.kts")
            ktlint(rootProject.libs.versions.ktlint.get())
        }
    }
}

// فحص الثغرات المعروفة في المكتبات (OWASP): يفشل البناء عند ثغرة بدرجة 7 فأعلى.
// نفحص كل وحدة على حدة (dependencyCheckAnalyze) لأن الفحص المجمّع يحلّ تبعيات وحدات أخرى
// وهذا ممنوع في Gradle 9. ونفحص فقط ما يُشحن داخل التطبيق (release runtime).
allprojects {
    // رفع مكتبات ضمنية قديمة فيها ثغرات معروفة إلى إصدارات آمنة.
    // فقط على ما يُشحن داخل التطبيق: أدوات البناء (مثل Lint) تحتاج إصداراتها الخاصة.
    configurations.matching { c ->
        (c.name.endsWith("RuntimeClasspath") || c.name.endsWith("CompileClasspath") || c.name in setOf("runtimeClasspath", "compileClasspath")) &&
            !c.name.contains("Test") && !c.name.startsWith("lint")
    }.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "com.google.guava" && requested.name == "guava") {
                useVersion(rootProject.libs.versions.guava.get())
                because("CVE-2023-2976 وCVE-2020-8908 في الإصدارات القديمة")
            }
            if (requested.group == "androidx.work") {
                useVersion(rootProject.libs.versions.work.get())
                because("AdMob يسحب work-runtime 2.7.0 وفيه protobuf-javalite 3.10.0 (CVE-2022-3171 وCVE-2024-7254)")
            }
            if (requested.group == "org.jetbrains.kotlin" && requested.name in setOf("kotlin-stdlib-jdk7", "kotlin-stdlib-jdk8")) {
                useVersion(rootProject.libs.versions.kotlin.get())
                because("توحيد إصدار Kotlin وتجنّب إصدارات قديمة فيها ثغرات")
            }
        }
    }
    apply(plugin = rootProject.libs.plugins.dependency.check.get().pluginId)
    configure<org.owasp.dependencycheck.gradle.extension.DependencyCheckExtension> {
        failBuildOnCVSS = 7f
        formats = listOf("HTML", "SARIF")
        suppressionFile = rootProject.file("config/owasp/suppressions.xml").path
        val nvdKey = System.getenv("NVD_API_KEY").orEmpty()
        if (nvdKey.isNotBlank()) {
            nvd.apiKey = nvdKey
        } else {
            // بلا مفتاح يسمح NVD بخمسة طلبات كل 30 ثانية: نبطئ الطلبات كي لا نُرفض (429)
            nvd.delay = 16000
            nvd.maxRetryCount = 20
        }
        analyzers.assemblyEnabled = false
        scanConfigurations = listOf("releaseRuntimeClasspath", "runtimeClasspath")
    }
}
