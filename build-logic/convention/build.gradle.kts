// إضافات الاتفاقيات: إعداد Gradle المشترك لكل الوحدات في مكان واحد
plugins {
    `kotlin-dsl`
}

java { toolchain { languageVersion.set(JavaLanguageVersion.of(21)) } }

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "supercontroller.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "supercontroller.android.library"
            implementationClass = "AndroidLibraryConventionPlugin"
        }
        register("androidDynamicFeature") {
            id = "supercontroller.android.dynamic.feature"
            implementationClass = "AndroidDynamicFeatureConventionPlugin"
        }
        register("androidCompose") {
            id = "supercontroller.android.compose"
            implementationClass = "AndroidComposeConventionPlugin"
        }
        register("jvmLibrary") {
            id = "supercontroller.jvm.library"
            implementationClass = "JvmLibraryConventionPlugin"
        }
        register("hilt") {
            id = "supercontroller.hilt"
            implementationClass = "HiltConventionPlugin"
        }
    }
}
