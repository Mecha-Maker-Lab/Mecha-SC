package com.mmlab.supercontroller.crash

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.ArrayDeque
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * حارس الأعطال: يسجّل أي عطل محليًا ثم يمرّره لمعالج النظام، ويعدّ الأعطال المتتالية عند البدء.
 * بعد عطلين متتاليين خلال أول 10 ثوانٍ يدخل التطبيق الوضع الآمن لجلسة واحدة: لا إعلانات ولا طلب مراجعة.
 * التحكم من السيارة يبقى يعمل في الوضع الآمن لأنه الوظيفة الأساسية.
 */
@Singleton
class CrashGuard @Inject constructor(@ApplicationContext context: Context, private val crashLog: CrashLogRepository) {
    private val prefs = context.getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
    private val screens = ArrayDeque<String>()
    private val _safeMode = MutableStateFlow(false)
    val safeMode: StateFlow<Boolean> = _safeMode.asStateFlow()

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashLog.record(error, synchronized(screens) { screens.toList() }) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** عند كل بدء للعملية: نقرأ العداد ونزيده، ثم نصفّره إن بقي التطبيق مستقرًا. */
    fun onProcessStart() {
        val before = prefs.getInt(KEY_STARTUP_CRASHES, 0)
        _safeMode.value = before >= SAFE_MODE_AFTER
        prefs.edit { putInt(KEY_STARTUP_CRASHES, before + 1) }
        Handler(Looper.getMainLooper()).postDelayed({ prefs.edit { putInt(KEY_STARTUP_CRASHES, 0) } }, STABLE_AFTER_MS)
    }

    /** اسم عام للشاشة فقط (بلا معاملات) يرافق تقرير العطل. */
    fun recordScreen(name: String) = synchronized(screens) {
        if (screens.size == MAX_SCREENS) screens.removeFirst()
        screens.addLast(name)
    }

    private companion object {
        const val KEY_STARTUP_CRASHES = "startup_crashes"
        const val SAFE_MODE_AFTER = 2
        const val STABLE_AFTER_MS = 10_000L
        const val MAX_SCREENS = 5
    }
}
