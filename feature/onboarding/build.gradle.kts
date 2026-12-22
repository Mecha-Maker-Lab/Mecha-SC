// ميزة: onboarding
plugins {
    id("mechasm.android.library")
    id("mechasm.android.compose")
    id("mechasm.hilt")
}

android {
    namespace = "com.mmlab.mechasm.feature.onboarding"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:control"))
    implementation(project(":designsystem"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
