// نظام تصميم عائلة MMLab لتطبيق OzTok: الرموز (ألوان، خطوط، أشكال، حركة) والمكوّنات المشتركة
plugins {
    id("oztok.android.library")
    id("oztok.android.compose")
}

android {
    namespace = "com.mmlab.oztok.designsystem"
}

dependencies {
    implementation(libs.core.ktx)
}
