// نظام تصميم عائلة MMLab لتطبيق Super Controller: الرموز (ألوان، خطوط، أشكال، حركة) والمكوّنات المشتركة
plugins {
    id("supercontroller.android.library")
    id("supercontroller.android.compose")
}

android {
    namespace = "com.mmlab.supercontroller.designsystem"
}

dependencies {
    implementation(libs.core.ktx)
}
