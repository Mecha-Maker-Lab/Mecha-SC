package com.mmlab.mechasm.readiness

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.mmlab.mechasm.R
import com.mmlab.mechasm.core.control.ControlAccessibilityService

/** فحص واحد في صفحة الجاهزية. [required] = يلزم للتحكم الأساسي؛ غيره اختياري حسب ما تستخدمه. */
data class Check(
    val id: String,
    val title: Int,
    val why: Int,
    val ok: Boolean,
    val required: Boolean,
    /** إذن وقت التشغيل يُطلب من الحوار مباشرة، أو null لفتح صفحة الإعدادات. */
    val permission: String? = null,
)

/** فحص الصحة: كل ما يحتاجه التطبيق، مع زر «أصلحها» لكل نقص. */
object Readiness {
    fun checks(context: Context): List<Check> {
        val pm = context.getSystemService(PowerManager::class.java)
        fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return listOf(
            Check("accessibility", R.string.rd_access, R.string.rd_access_why, ControlAccessibilityService.isEnabled(context), required = true),
            Check("battery", R.string.rd_battery, R.string.rd_battery_why, pm.isIgnoringBatteryOptimizations(context.packageName), required = false),
            Check(
                "mic",
                R.string.rd_mic,
                R.string.rd_mic_why,
                granted(Manifest.permission.RECORD_AUDIO),
                required = false,
                permission = Manifest.permission.RECORD_AUDIO,
            ),
        )
    }

    /** صفحة الإعدادات التي تصلح الفحص. */
    fun fixIntent(context: Context, id: String): Intent {
        val pkg = "package:${context.packageName}".toUri()
        return when (id) {
            "accessibility" -> ControlAccessibilityService.settingsIntent(context)
            "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
