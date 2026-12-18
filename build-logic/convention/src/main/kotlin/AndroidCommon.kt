import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType

/**
 * إعداد Android المشترك بين التطبيق والمكتبات: إصدارات SDK، Java 17،
 * وفحص Lint الصارم، واختبارات Robolectric مع الموارد.
 */
internal fun Project.configureAndroidCommon(extension: CommonExtension) {
    extension.apply {
        // أحدث منصة مستقرة 37.2 (مكتبات Compose الحالية تتطلب 37.1 على الأقل)
        compileSdk { version = release(Sdk.COMPILE) { minorApiLevel = Sdk.COMPILE_MINOR } }
        defaultConfig.minSdk = Sdk.MIN
        compileOptions.sourceCompatibility = JavaVersion.VERSION_17
        compileOptions.targetCompatibility = JavaVersion.VERSION_17
        lint.abortOnError = true
        lint.warningsAsErrors = false
        lint.checkDependencies = false
        testOptions.unitTests.isIncludeAndroidResources = true
    }
    // ذاكرة كافية لاختبارات اللقطات
    tasks.withType<Test>().configureEach {
        maxHeapSize = "3g"
        // Hilt يولّد أصناف اختبار حتى في الوحدات التي لا اختبارات فيها؛ لا نعدّ ذلك خطأً
        failOnNoDiscoveredTests.set(false)
    }
}
