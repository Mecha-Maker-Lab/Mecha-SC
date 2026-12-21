import com.android.build.api.dsl.DynamicFeatureExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** اتفاقية وحدات التنزيل عند الطلب (Play Feature Delivery): الإعداد المشترك نفسه، والنكهات تطابق التطبيق. */
class AndroidDynamicFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.dynamic-feature")
        extensions.configure<DynamicFeatureExtension> {
            configureAndroidCommon(this)
            flavorDimensions += "edition"
            productFlavors {
                create("play") { dimension = "edition" }
                create("owner") { dimension = "edition" }
            }
        }
    }
}
