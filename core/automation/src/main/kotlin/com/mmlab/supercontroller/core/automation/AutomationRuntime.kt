package com.mmlab.supercontroller.core.automation

import android.content.Context
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.control.ControlRequest
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationSurfaces
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Optional
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * يربط كل شيء عند بدء العملية: يراقب قائمة الأتمتات ليعيد المنبّهات ويشغّل/يوقف خدمة المراقبة،
 * ويحوّل أحداث التحكم والأجهزة (التطبيق الظاهر، زر «شغّل أتمتة»، حالة الأجهزة) إلى أحداث مُشغِّل.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class AutomationRuntime @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: AutomationRepository,
    private val history: RunHistoryRepository,
    private val planner: AlarmPlanner,
    private val hub: AutomationHub,
    private val bus: ControlBus,
    private val notifier: RunNotifier,
    private val devices: Optional<DeviceHub>,
    private val surfaces: AutomationSurfaces,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        notifier.ensureChannels()
        repo.automations.onEach { list ->
            planner.rescheduleAll()
            AutomationService.sync(context, needsMonitoring(list), needsLocation(list))
            // الويدجت يعرض أسماء الأتمتات: يُحدَّث عند أي تعديل أو حذف
            surfaces.refresh()
        }.launchIn(scope)
        // فتح/إغلاق التطبيقات (من خدمة Accessibility: اسم الحزمة فقط)
        var last: String? = null
        bus.foregroundPackage.drop(1).distinctUntilChanged().onEach { pkg ->
            last?.let { hub.dispatch(TriggerEvent.AppChanged(it, opened = false)) }
            pkg?.let { hub.dispatch(TriggerEvent.AppChanged(it, opened = true)) }
            last = pkg
        }.launchIn(scope)
        bus.requests.filterIsInstance<ControlRequest.RunAutomation>().onEach { hub.runNow(it.automationId) }.launchIn(scope)
        // حالة الأجهزة تُستطلع فقط ما دامت أتمتة مفعّلة تعتمد عليها (توفير البطارية والشبكة)
        devices.getOrNull()?.let { d ->
            repo.automations.map { list -> list.any { it.enabled && it.trigger is Trigger.DeviceState } }
                .distinctUntilChanged()
                .flatMapLatest { needed -> if (needed) d.events else emptyFlow() }
                .onEach { hub.dispatch(it) }
                .launchIn(scope)
            // المنارات تُراقب فقط ما دامت أتمتة مفعّلة تعتمد عليها، وبمرشحات لمعرّفاتها وحدها
            repo.automations.map { beacons(it) }
                .distinctUntilChanged()
                .flatMapLatest { ids -> if (ids.isEmpty()) emptyFlow() else d.proximity(ids) }
                .onEach { hub.dispatch(it) }
                .launchIn(scope)
        }
        scope.launch { history.purgeOlderThan(System.currentTimeMillis() - HISTORY_MS) }
    }

    suspend fun refresh(fromBoot: Boolean) {
        start()
        planner.rescheduleAll()
        if (fromBoot) repo.all().let { AutomationService.sync(context, needsMonitoring(it), needsLocation(it)) }
    }

    companion object {
        /** سجل التشغيل يُحفظ 30 يومًا. */
        const val HISTORY_MS = 30L * 24 * 60 * 60 * 1000

        /** المُشغِّلات التي تحتاج خدمة مقدمة تستمع للنظام (الوقت يكفيه المنبّه). */
        fun needsMonitoring(list: List<Automation>): Boolean = list.any { a ->
            a.enabled && when (a.trigger) {
                is Trigger.BluetoothDevice, is Trigger.WifiNetwork, is Trigger.Charging, is Trigger.Battery,
                is Trigger.Screen, Trigger.IncomingCall, is Trigger.DeviceState, is Trigger.BleProximity,
                -> true

                else -> false
            }
        }

        /** المنارات واسم شبكة Wi-Fi يحتاجان نوع «موقع» للخدمة كي يعملا والتطبيق في الخلفية. */
        fun needsLocation(list: List<Automation>): Boolean = beacons(list).isNotEmpty() || list.any { it.enabled && it.trigger is Trigger.WifiNetwork }

        /** معرّفات المنارات في الأتمتات المفعّلة. */
        fun beacons(list: List<Automation>): Set<String> = list.filter { it.enabled }.mapNotNull { (it.trigger as? Trigger.BleProximity)?.beaconId }.toSet()
    }
}
