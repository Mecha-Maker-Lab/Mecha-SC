package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.runtime.staticCompositionLocalOf

/** نقرة الأزرار الميكانيكية: اهتزاز خفيف، وصوت إن فعّله المستخدم. التنفيذ في :app، والافتراضي صامت (المعاينات والاختبارات). */
fun interface MechaFeedback {
    fun click()
}

val LocalMechaFeedback = staticCompositionLocalOf { MechaFeedback { } }
