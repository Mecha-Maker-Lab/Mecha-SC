// وحدة التحكم: أزرار الصوت والسماعة (MediaSession) والصوت والتمرير، وتنفيذ الإيماءات (AccessibilityService)
plugins {
    id("mechasm.android.library")
    id("mechasm.android.compose")
    id("mechasm.hilt")
}

android {
    namespace = "com.mmlab.mechasm.core.control"
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":designsystem"))
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
