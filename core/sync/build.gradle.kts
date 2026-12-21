// وحدة المزامنة الاختيارية مع Google Drive (مجلد بيانات التطبيق المخفي) وربط حساب Google
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
}

android {
    namespace = "com.mmlab.supercontroller.core.sync"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.activity)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.work.testing)
}
