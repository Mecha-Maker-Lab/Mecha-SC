// وحدة الأجهزة: الاتصال المحلي (Hue وHome Assistant وMQTT وWake-on-LAN وRoku) والاكتشاف وتخزين الأجهزة المقترنة
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.mmlab.supercontroller.core.devices"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(libs.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
