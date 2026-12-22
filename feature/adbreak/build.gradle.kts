// ميزة: الاستراحة الإعلانية (إعلان إجباري بعد 50 ثم 30 تمريرة بالتناوب)
plugins {
    id("mechasm.android.library")
    id("mechasm.android.compose")
    id("mechasm.hilt")
}

android {
    namespace = "com.mmlab.mechasm.feature.adbreak"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":designsystem"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
