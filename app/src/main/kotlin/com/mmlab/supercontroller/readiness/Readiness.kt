package com.mmlab.supercontroller.readiness

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.automation.NotificationWatcher
import com.mmlab.supercontroller.core.control.ControlAccessibilityService
import com.mmlab.supercontroller.core.devices.LocalNetwork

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
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AlarmManager::class.java)
        fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        return listOfNotNull(
            Check("accessibility", R.string.rd_access, R.string.rd_access_why, ControlAccessibilityService.isEnabled(context), required = true),
            Check(
                "notifications",
                R.string.rd_notif,
                R.string.rd_notif_why,
                nm.areNotificationsEnabled() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)),
                required = true,
                permission = Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU },
            ),
            Check(
                "bluetooth",
                R.string.rd_bt,
                R.string.rd_bt_why,
                granted(Manifest.permission.BLUETOOTH_CONNECT),
                required = false,
                permission = Manifest.permission.BLUETOOTH_CONNECT,
            ),
            Check("battery", R.string.rd_battery, R.string.rd_battery_why, pm.isIgnoringBatteryOptimizations(context.packageName), required = false),
            Check(
                "alarms",
                R.string.rd_alarms,
                R.string.rd_alarms_why,
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms(),
                required = false,
            ),
            Check("listener", R.string.rd_listener, R.string.rd_listener_why, NotificationWatcher.isEnabled(context), required = false),
            Check("dnd", R.string.rd_dnd, R.string.rd_dnd_why, nm.isNotificationPolicyAccessGranted, required = false),
            Check(
                "mic",
                R.string.rd_mic,
                R.string.rd_mic_why,
                granted(Manifest.permission.RECORD_AUDIO),
                required = false,
                permission = Manifest.permission.RECORD_AUDIO,
            ),
            // Android 17+ فقط: الوصول إلى الأجهزة على شبكة البيت
            if (LocalNetwork.required) {
                Check("lan", R.string.rd_lan, R.string.rd_lan_why, LocalNetwork.granted(context), required = false, permission = LocalNetwork.PERMISSION)
            } else {
                null
            },
        )
    }

    /** صفحة الإعدادات التي تصلح الفحص. */
    fun fixIntent(context: Context, id: String): Intent {
        val pkg = "package:${context.packageName}".toUri()
        return when (id) {
            "accessibility" -> ControlAccessibilityService.settingsIntent(context)

            "notifications" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

            "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)

            "alarms" -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)

            "listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, NotificationWatcher.component(context).flattenToString())

            "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
