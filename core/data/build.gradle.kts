// طبقة البيانات: الإعدادات المحلية، الرصيد دون إنترنت، وخدمات Firebase (الدخول، الرصيد، الخطط)
plugins {
    id("oztok.android.library")
    id("oztok.hilt")
    alias(libs.plugins.kotlin.serialization)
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
}
