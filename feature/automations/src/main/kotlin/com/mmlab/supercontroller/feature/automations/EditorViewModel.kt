package com.mmlab.supercontroller.feature.automations

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationLimits
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.Condition
import com.mmlab.supercontroller.core.domain.automation.IdGenerator
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.devices.BeaconSighting
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.devices.Scene
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class EditorUiState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    /** وضع المحترف يُظهر الشروط والخيارات المتقدمة. */
    val pro: Boolean = false,
    val name: String = "",
    val trigger: Trigger? = null,
    val conditions: List<Condition> = emptyList(),
    val actions: List<ActionStep> = emptyList(),
    val cooldownMinutes: Int = 0,
    val oncePerDay: Boolean = false,
    val notifyOnRun: Boolean = false,
    /** أخطاء التحقق (مفاتيح من AutomationLimits.validate). */
    val errors: List<String> = emptyList(),
    /** أجهزة «أجهزتي» ومشاهدها لاختيارها في المُشغِّل والإجراءات. */
    val homeDevices: List<Device> = emptyList(),
    val scenes: List<Scene> = emptyList(),
    /** منارات Bluetooth القريبة (الأقوى إشارة أولًا) لمُشغِّل القرب. */
    val beacons: List<BeaconSighting> = emptyList(),
    val scanningBeacons: Boolean = false,
)

sealed interface EditorEvent {
    data class Name(val value: String) : EditorEvent
    data class SetTrigger(val trigger: Trigger) : EditorEvent
    data class AddCondition(val condition: Condition) : EditorEvent
    data class RemoveCondition(val index: Int) : EditorEvent
    data class AddAction(val action: Action, val delaySeconds: Int) : EditorEvent
    data class ReplaceAction(val index: Int, val action: Action, val delaySeconds: Int) : EditorEvent
    data class RemoveAction(val index: Int) : EditorEvent
    data class MoveAction(val from: Int, val to: Int) : EditorEvent
    data class Cooldown(val minutes: Int) : EditorEvent
    data class OncePerDay(val on: Boolean) : EditorEvent
    data class Notify(val on: Boolean) : EditorEvent
    data object Save : EditorEvent

    /** بحث قصير عن المنارات (بعد منح الإذن في الشاشة) وإيقافه. */
    data object ScanBeacons : EditorEvent
    data object StopBeacons : EditorEvent
}

/** نتيجة الحفظ: [isNew] يحدد عرض الإعلان البيني بعد حفظ أتمتة جديدة. */
data class Saved(val id: String, val isNew: Boolean)

@HiltViewModel
class EditorViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repo: AutomationRepository,
    private val ids: IdGenerator,
    hub: Optional<DeviceHub>,
    settings: SettingsRepository,
) : ViewModel() {
    private val hub: DeviceHub? = hub.getOrNull()
    private var beaconScan: Job? = null
    private val id: String? = handle.get<String>(ARG)?.takeIf { it.isNotBlank() }
    private var original: Automation? = null
    private val state = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = state.asStateFlow()
    private val savedFlow = MutableSharedFlow<Saved>(extraBufferCapacity = 1)
    val saved: SharedFlow<Saved> = savedFlow

    init {
        viewModelScope.launch {
            val a = id?.let { repo.get(it) }
            original = a
            state.update { s ->
                if (a == null) {
                    s.copy(loaded = true)
                } else {
                    s.copy(
                        loaded = true, isNew = false, name = a.name, trigger = a.trigger, conditions = a.conditions, actions = a.actions,
                        cooldownMinutes = a.cooldownMinutes, oncePerDay = a.oncePerDay, notifyOnRun = a.notifyOnRun,
                    )
                }
            }
        }
        settings.settings.onEach { st -> state.update { it.copy(pro = st.proMode) } }.launchIn(viewModelScope)
        // قائمة الأجهزة والمشاهد تتبع المحور؛ والتحديث يجلب المشاهد من المنصات
        this.hub?.let { h ->
            combine(h.devices, h.scenes) { d, sc -> d to sc }
                .onEach { (d, sc) -> state.update { it.copy(homeDevices = d, scenes = sc) } }
                .launchIn(viewModelScope)
            viewModelScope.launch { runCatching { h.refresh() } }
        }
    }

    fun onEvent(e: EditorEvent) {
        // الحفظ يقرأ الحالة ويكتبها بنفسه، فلا يمر بالمختزل
        when (e) {
            EditorEvent.Save -> save()
            EditorEvent.ScanBeacons -> scanBeacons()
            EditorEvent.StopBeacons -> stopBeacons()
            else -> state.update { s -> reduce(s, e) }
        }
    }

    /** يجمع المنارات لثوانٍ ثم يتوقف وحده؛ كل منارة تظهر مرة بآخر قوة إشارة. */
    private fun scanBeacons() {
        val h = hub ?: return
        if (beaconScan?.isActive == true) return
        state.update { it.copy(scanningBeacons = true, beacons = emptyList()) }
        beaconScan = viewModelScope.launch {
            withTimeoutOrNull(BEACON_SCAN_MS) {
                h.scanBeacons().collect { b ->
                    state.update { s -> s.copy(beacons = (s.beacons.filterNot { it.id == b.id } + b).sortedByDescending { it.rssi }) }
                }
            }
            state.update { it.copy(scanningBeacons = false) }
        }
    }

    private fun stopBeacons() {
        beaconScan?.cancel()
        state.update { it.copy(scanningBeacons = false) }
    }

    private fun reduce(s: EditorUiState, e: EditorEvent): EditorUiState = when (e) {
        is EditorEvent.Name -> s.copy(name = e.value.take(AutomationLimits.MAX_NAME))

        is EditorEvent.SetTrigger -> s.copy(trigger = e.trigger, scanningBeacons = false).also { beaconScan?.cancel() }

        is EditorEvent.AddCondition -> s.copy(conditions = s.conditions + e.condition)

        is EditorEvent.RemoveCondition -> s.copy(conditions = s.conditions.filterIndexed { i, _ -> i != e.index })

        is EditorEvent.AddAction -> if (s.actions.size >=
            AutomationLimits.MAX_ACTIONS
        ) {
            s
        } else {
            s.copy(actions = s.actions + ActionStep(e.action, e.delaySeconds))
        }

        is EditorEvent.ReplaceAction -> s.copy(
            actions = s.actions.mapIndexed { i, a -> if (i == e.index) ActionStep(e.action, e.delaySeconds) else a },
        )

        is EditorEvent.RemoveAction -> s.copy(actions = s.actions.filterIndexed { i, _ -> i != e.index })

        is EditorEvent.MoveAction -> s.copy(actions = s.actions.toMutableList().apply { if (e.to in indices) add(e.to, removeAt(e.from)) })

        is EditorEvent.Cooldown -> s.copy(cooldownMinutes = e.minutes.coerceIn(0, AutomationLimits.MAX_COOLDOWN_MINUTES))

        is EditorEvent.OncePerDay -> s.copy(oncePerDay = e.on)

        is EditorEvent.Notify -> s.copy(notifyOnRun = e.on)

        EditorEvent.Save, EditorEvent.ScanBeacons, EditorEvent.StopBeacons -> s
    }

    /** الحفظ بعد التحقق؛ رابط Webhook يُرفض إن خالف سياسة الشبكة المحلية. */
    private fun save() {
        val s = state.value
        val trigger = s.trigger ?: return run { state.update { it.copy(errors = listOf("trigger")) } }
        val a = Automation(
            id = original?.id ?: ids.newId(),
            name = s.name.trim(),
            trigger = trigger,
            conditions = s.conditions,
            actions = s.actions,
            enabled = original?.enabled ?: true,
            cooldownMinutes = s.cooldownMinutes,
            oncePerDay = s.oncePerDay,
            notifyOnRun = s.notifyOnRun,
            createdAt = original?.createdAt ?: 0,
        )
        // التحقق يشمل سياسة الروابط: HTTP على الشبكة المحلية فقط
        val errors = AutomationLimits.validate(a)
        if (errors.isNotEmpty()) {
            state.update { it.copy(errors = errors) }
            return
        }
        viewModelScope.launch {
            repo.save(a)
            savedFlow.emit(Saved(a.id, original == null))
        }
    }

    companion object {
        const val ARG = "id"
        private const val BEACON_SCAN_MS = 20_000L
    }
}
