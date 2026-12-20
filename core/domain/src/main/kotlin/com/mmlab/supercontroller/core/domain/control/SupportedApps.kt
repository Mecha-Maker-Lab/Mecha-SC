package com.mmlab.supercontroller.core.domain.control

/** تطبيقات TikTok المدعومة فقط. أي تطبيق آخر في المقدمة ⇒ لا نفعل شيئًا. */
object SupportedApps {
    val packages: Set<String> = setOf(
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go",
        "com.tiktok.lite.go",
    )

    fun isSupported(packageName: CharSequence?): Boolean = packageName != null && packageName.toString() in packages
}
