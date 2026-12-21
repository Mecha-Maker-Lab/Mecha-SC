package com.mmlab.supercontroller.core.automation

import android.content.pm.PackageManager
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** حالة Shizuku كما تعرضها الواجهة. */
enum class ShizukuStatus { OFF, NOT_RUNNING, NEEDS_PERMISSION, READY }

/**
 * Shizuku اختياري تمامًا: يفعّله المستخدم من الإعدادات، ويُستخدم فقط لتبديل Wi-Fi وBluetooth.
 * بدونه تعود هذه الإجراءات بسبب «يحتاج Shizuku» واضح، ولا شيء آخر يتأثر.
 */
@Singleton
class ShizukuBridge @Inject constructor(private val settings: SettingsRepository, @IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun status(): ShizukuStatus = when {
        !settings.current().shizuku -> ShizukuStatus.OFF
        !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> ShizukuStatus.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuStatus.NEEDS_PERMISSION
        else -> ShizukuStatus.READY
    }

    /** يطلب إذن Shizuku (يظهر حوار Shizuku نفسه). */
    fun requestPermission() {
        runCatching { if (Shizuku.pingBinder()) Shizuku.requestPermission(REQUEST_CODE) }
    }

    /**
     * أوامر ثابتة فقط من هذا الملف (svc wifi/bluetooth)؛ لا نمرر أي نص من المستخدم إلى الصدفة.
     * newProcess خاصة في API 13، فنصل إليها بالانعكاس كما توصي وثائق Shizuku للأوامر البسيطة.
     */
    suspend fun run(command: String): ActionResult = withContext(io) {
        if (command !in ALLOWED) return@withContext ActionResult.Failed(RunReason.UNKNOWN)
        if (status() != ShizukuStatus.READY) return@withContext ActionResult.Failed(RunReason.SHIZUKU_REQUIRED)
        runCatching {
            val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            m.isAccessible = true
            val p = m.invoke(null, command.split(' ').toTypedArray(), null, null) as Process
            p.waitFor()
        }.fold(
            onSuccess = { if (it == 0) ActionResult.Done else ActionResult.Failed(RunReason.UNKNOWN) },
            onFailure = { ActionResult.Failed(RunReason.SHIZUKU_REQUIRED) },
        )
    }

    private companion object {
        const val REQUEST_CODE = 7301
        val ALLOWED = setOf("svc wifi enable", "svc wifi disable", "svc bluetooth enable", "svc bluetooth disable")
    }
}
