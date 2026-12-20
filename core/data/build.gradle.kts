// طبقة البيانات: الإعدادات المحلية وعدّاد الاستراحات الإعلانية (DataStore)
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
    alias(libs.plugins.kover)
}

android {
    namespace = "com.mmlab.supercontroller.core.data"
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)
    implementation(libs.core.ktx)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// بوابة التغطية: 70% على الأقل لطبقة البيانات.
// يُستثنى الكود المولَّد من Hilt، ومتتبّع النشاط الظاهر (يُختبر في التطبيق نفسه).
kover {
    reports {
        filters {
            excludes {
                classes(
                    "com.mmlab.supercontroller.core.data.di.*",
                    "com.mmlab.supercontroller.core.data.CurrentActivity*",
                    "hilt_aggregated_deps.*",
                    "*_Factory*",
                    "*_HiltModules*",
                    "*Hilt_*",
                    "*_AssistedFactory*",
                    "*BuildConfig",
                )
            }
        }
        verify {
            rule { minBound(70) }
        }
    }
}
