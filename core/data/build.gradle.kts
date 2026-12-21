// طبقة البيانات: Room (الأتمتة، السجل، الإحصاءات)، DataStore (الإعدادات، الربط، الإيجار)، Tink (بيانات الاعتماد)
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
    alias(libs.plugins.kover)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.mmlab.supercontroller.core.data"
}

// تصدير مخططات Room لاختبارات الترحيل من كل إصدار سابق
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.tink.android)
    testImplementation(libs.room.testing)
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
