// ميزة: settings
plugins {
    id("mechasm.android.library")
    id("mechasm.android.compose")
    id("mechasm.hilt")
}

android {
    namespace = "com.mmlab.mechasm.feature.settings"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:control"))
    implementation(project(":designsystem"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.appcompat)
    implementation(libs.activity.compose)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
