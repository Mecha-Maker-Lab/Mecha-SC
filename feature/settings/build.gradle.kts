// ميزة: settings
plugins {
    id("supercontroller.android.library")
    id("supercontroller.android.compose")
    id("supercontroller.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.mmlab.supercontroller.feature.settings"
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
