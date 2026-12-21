// وحدة الرأس والعين: تُنزَّل من Play عند تفعيل الطريقة فقط (MediaPipe ونموذج الوجه والكاميرا)، فلا تُثقل التطبيق
plugins {
    id("supercontroller.android.dynamic.feature")
}

android {
    namespace = "com.mmlab.supercontroller.feature.headeye"
    // النموذج مضغوط أصلًا؛ ضغطه ثانية يبطئ تحميله دون توفير يُذكر
    androidResources { noCompress += "task" }
    buildTypes {
        release { proguardFiles("proguard-rules.pro") }
    }
}

dependencies {
    implementation(project(":app"))
    implementation(project(":core:domain"))
    implementation(project(":core:control"))
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.play.feature.delivery)
}
