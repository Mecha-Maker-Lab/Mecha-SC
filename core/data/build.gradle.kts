// طبقة البيانات: الإعدادات المحلية، الرصيد دون إنترنت، وخدمات Firebase (الدخول، الرصيد، الخطط)
plugins {
    id("oztok.android.library")
    id("oztok.hilt")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

android {
    namespace = "com.mmlab.oztok.core.data"
}

dependencies {
    api(project(":core:domain"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.datastore.preferences)
    implementation(libs.core.ktx)
    implementation(libs.work.runtime)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.config)
    implementation(libs.billing)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// بوابة التغطية: 70% على الأقل لطبقة البيانات.
// تُستثنى المحوّلات الرقيقة حول SDKs التي لا تعمل إلا مع خدمات Google الحقيقية (تُختبر يدويًا وفي CI على المحاكي)،
// والكود المولَّد من Hilt.
kover {
    reports {
        filters {
            excludes {
                classes(
                    "com.mmlab.oztok.core.data.di.*",
                    "com.mmlab.oztok.core.data.server.FirebaseServerApi*",
                    "com.mmlab.oztok.core.data.auth.FirebaseAuthRepository*",
                    "com.mmlab.oztok.core.data.billing.PlayBillingRepository*",
                    "com.mmlab.oztok.core.data.FirebaseGate*",
                    "com.mmlab.oztok.core.data.CurrentActivity*",
                    "com.mmlab.oztok.core.data.plan.RemoteConfigPlanRepository*",
                    "com.mmlab.oztok.core.data.balance.SyncWorker*",
                    "com.mmlab.oztok.core.data.balance.WorkManagerSyncScheduler*",
                    "hilt_aggregated_deps.*",
                    "*_Factory*", "*_HiltModules*", "*Hilt_*", "*_AssistedFactory*", "*BuildConfig",
                )
            }
        }
        verify {
            rule { minBound(70) }
        }
    }
}
