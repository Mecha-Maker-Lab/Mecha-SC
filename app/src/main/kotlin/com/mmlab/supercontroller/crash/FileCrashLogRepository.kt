package com.mmlab.supercontroller.crash

import android.content.Context
import android.os.Build
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * سجل أعطال محلي على الجهاز فقط: آخر 5 أعطال، بيانات تقنية فقط.
 * لا نحفظ نص رسالة الاستثناء لأنها قد تحمل محتوى المستخدم؛ نحفظ اسم الصنف وأسطر المكدس فقط.
 * لا يُرسل أي شيء إلا إذا اختار المستخدم إرفاقه بنفسه في "تواصل معنا".
 */
@Singleton
class FileCrashLogRepository @Inject constructor(@ApplicationContext context: Context) : CrashLogRepository {
    private val dir = File(context.noBackupFilesDir, "crash").apply { mkdirs() }
    private val unreadMarker = File(dir, "unread")

    @Synchronized
    override fun record(error: Throwable, lastScreens: List<String>) {
        val entry = buildString {
            appendLine("time: ${utcNow()}")
            appendLine("app: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("screens: ${lastScreens.joinToString(" > ")}")
            var cause: Throwable? = error
            var depth = 0
            while (cause != null && depth < MAX_CAUSES) {
                appendLine((if (depth == 0) "" else "caused by: ") + cause.javaClass.name)
                cause.stackTrace.take(MAX_FRAMES).forEach { appendLine("  at $it") }
                cause = cause.cause
                depth++
            }
        }
        val files = entries()
        files.drop(MAX_ENTRIES - 1).forEach { it.delete() }
        File(dir, "crash_${System.currentTimeMillis()}.txt").writeText(entry)
        unreadMarker.writeText("1")
    }

    override fun report(): String? = entries().takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR) { it.readText() }

    override fun hasUnreadCrash(): Boolean = unreadMarker.exists()

    override fun markRead() {
        unreadMarker.delete()
    }

    @Synchronized
    override fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    // الأحدث أولًا
    private fun entries(): List<File> = dir.listFiles { f -> f.name.startsWith("crash_") }.orEmpty().sortedByDescending { it.name }

    private fun utcNow(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    private companion object {
        const val MAX_ENTRIES = 5
        const val MAX_FRAMES = 25
        const val MAX_CAUSES = 3
        const val SEPARATOR = "\n----\n"
    }
}
