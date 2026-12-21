// ميزة: الأتمتة (القائمة، القوالب، المحرر خطوة بخطوة، السجل، المشاركة)
plugins {
    id("supercontroller.android.library")
    id("supercontroller.android.compose")
    id("supercontroller.hilt")
}

android {
    namespace = "com.mmlab.supercontroller.feature.automations"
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
    implementation(libs.activity.compose)
    implementation(libs.zxing.core)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
