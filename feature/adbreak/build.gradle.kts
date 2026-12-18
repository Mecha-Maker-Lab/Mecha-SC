// ميزة: الاستراحة الإعلانية (إعلان إجباري بعد 50 ثم 30 تمريرة بالتناوب)
plugins {
    id("oztok.android.library")
    id("oztok.android.compose")
    id("oztok.hilt")
}

android {
    namespace = "com.mmlab.oztok.feature.adbreak"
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
