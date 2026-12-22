// نظام تصميم عائلة MMLab لتطبيق Mecha SM: الرموز (ألوان، خطوط، أشكال، حركة) والمكوّنات المشتركة
plugins {
    id("mechasm.android.library")
    id("mechasm.android.compose")
}

android {
    namespace = "com.mmlab.mechasm.designsystem"
}

dependencies {
    implementation(libs.core.ktx)
}
