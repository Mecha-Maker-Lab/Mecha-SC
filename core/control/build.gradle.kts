// وحدة التحكم: استقبال أزرار السيارة (MediaSession)، وتنفيذ الإيماءات على TikTok (AccessibilityService)،
// والتشغيل التلقائي عند اتصال سيارة المستخدم عبر Bluetooth
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
}

android {
    namespace = "com.mmlab.supercontroller.core.control"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
