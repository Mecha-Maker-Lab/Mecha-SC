// وحدة تشغيل الأتمتة: خدمة المقدمة، والمنبّهات، والمستقبِلات، ومنفّذ الإجراءات على Android
plugins {
    id("supercontroller.android.library")
    id("supercontroller.hilt")
}

android {
    namespace = "com.mmlab.supercontroller.core.automation"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:control"))
    implementation(project(":core:devices"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
