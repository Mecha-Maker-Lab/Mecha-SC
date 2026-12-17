import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** اتفاقية Hilt: KSP + إضافة Hilt + المكتبة والمعالج. */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.google.devtools.ksp")
        pluginManager.apply("com.google.dagger.hilt.android")
        dependencies {
            add("implementation", libs.findLibrary("hilt-android").get())
            add("ksp", libs.findLibrary("hilt-compiler").get())
            // قارئ بيانات Kotlin أحدث للمعالج (KSP ومهمة التجميع في وحدة التطبيق)
            add("ksp", libs.findLibrary("kotlin-metadata-jvm").get())
            add("annotationProcessor", libs.findLibrary("kotlin-metadata-jvm").get())
        }
    }
}
