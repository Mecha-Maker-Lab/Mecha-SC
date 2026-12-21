package com.mmlab.supercontroller.core.automation

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.mmlab.supercontroller.core.domain.automation.AutomationLauncher
import com.mmlab.supercontroller.core.domain.automation.AutomationRunner
import com.mmlab.supercontroller.core.domain.automation.PhoneContext
import com.mmlab.supercontroller.core.domain.automation.RunReport
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * نقطة الدخول الوحيدة للأحداث: حدث ← تقييم كل الأتمتات ← تنفيذ ← إشعار.
 * الأحداث تُعالج واحدًا تلو الآخر (Mutex) حتى لا يتداخل تشغيلان للأتمتة نفسها.
 */
@Singleton
class AutomationHub @Inject constructor(
    @ApplicationContext private val context: Context,
    private val runner: AutomationRunner,
    private val settings: SettingsRepository,
    private val notifier: RunNotifier,
) : AutomationLauncher {
    private val lock = Mutex()

    /** أجهزة Bluetooth المتصلة الآن (للشرط «جهاز متصل»). */
    private val connected = ConcurrentHashMap.newKeySet<String>()

    suspend fun dispatch(event: TriggerEvent): List<RunReport> = lock.withLock {
        if (event is TriggerEvent.BluetoothChanged) {
            if (event.connected) connected += event.address.uppercase() else connected -= event.address.uppercase()
        }
        runner.onEvent(event, phoneContext()).onEach(notifier::report)
    }

    override suspend fun runNow(id: String): RunReport? = lock.withLock { runner.runNow(id)?.also(notifier::report) }

    private suspend fun phoneContext(): PhoneContext = PhoneContext(
        now = ZonedDateTime.now(),
        batteryPercent = battery(),
        connectedDevices = connected + bondedConnected(),
        currentModeId = settings.current().quickMode?.name,
    )

    private fun battery(): Int {
        val i: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) level * PERCENT / scale else PERCENT
    }

    /** الأجهزة المقترنة المتصلة (عند بدء الخدمة بعد اتصال سابق). يحتاج BLUETOOTH_CONNECT. */
    private fun bondedConnected(): Set<String> = runCatching {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptySet()
        adapter.bondedDevices.filter { d ->
            runCatching { d.javaClass.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)
        }.map { it.address.uppercase() }.toSet()
    }.getOrDefault(emptySet())

    private companion object {
        const val PERCENT = 100
    }
}
