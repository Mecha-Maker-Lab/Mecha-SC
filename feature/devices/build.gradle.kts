// ميزة: الأجهزة (المنزل الذكي والتلفاز والحاسوب)
plugins {
    id("supercontroller.android.library")
    id("supercontroller.android.compose")
    id("supercontroller.hilt")
}

android {
    namespace = "com.mmlab.supercontroller.feature.devices"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:control"))
    implementation(project(":core:devices"))
    implementation(project(":designsystem"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
