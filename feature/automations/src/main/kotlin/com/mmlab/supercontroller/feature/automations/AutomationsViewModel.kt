package com.mmlab.supercontroller.feature.automations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec
import com.mmlab.supercontroller.core.domain.automation.AutomationLauncher
import com.mmlab.supercontroller.core.domain.automation.AutomationLimits
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationSurfaces
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.IdGenerator
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.RunRecord
import com.mmlab.supercontroller.core.domain.automation.Templates
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRules
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AutomationsUiState(
    val items: List<Automation> = emptyList(),
    val pause: PauseState = PauseState.None,
    /** خانات الأتمتة المتاحة (null = بلا حد). */
    val slots: Int? = AutomationLimits.FREE_SLOTS,
    val history: List<RunRecord> = emptyList(),
    /** هل يدعم المشغّل تثبيت اختصار أتمتة على الشاشة الرئيسية؟ */
    val canPin: Boolean = false,
) {
    val canAdd: Boolean get() = slots == null || items.size < slots
}

/** رسائل لحظية للواجهة (مفاتيح ثابتة، النص من الموارد). */
sealed interface AutomationsMessage {
    data class Ran(val outcome: RunOutcome?) : AutomationsMessage
    data class Imported(val count: Int) : AutomationsMessage
    data object ImportInvalid : AutomationsMessage
    data object ImportNeedsUpdate : AutomationsMessage
    data object NoSlots : AutomationsMessage
    data class Deleted(val id: String) : AutomationsMessage
    data class Created(val id: String) : AutomationsMessage
}

sealed interface AutomationsEvent {
    data class Toggle(val a: Automation, val on: Boolean) : AutomationsEvent
    data class RunNow(val id: String) : AutomationsEvent
    data class Delete(val id: String) : AutomationsEvent
    data class Undo(val id: String) : AutomationsEvent
    data object PauseHour : AutomationsEvent
    data object PauseIndefinite : AutomationsEvent
    data object Resume : AutomationsEvent
    data class FromTemplate(val key: String, val name: String) : AutomationsEvent
    data class Import(val text: String) : AutomationsEvent
    data object NoSlots : AutomationsEvent
    data class PinToHome(val a: Automation) : AutomationsEvent
}

@HiltViewModel
class AutomationsViewModel @Inject constructor(
    private val repo: AutomationRepository,
    private val history: RunHistoryRepository,
    private val launcher: AutomationLauncher,
    private val entitlements: EntitlementRepository,
    private val edition: Edition,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val surfaces: AutomationSurfaces,
) : ViewModel() {
    private val pause = MutableStateFlow(PauseState.None)
    private val slots = MutableStateFlow<Int?>(AutomationLimits.FREE_SLOTS)
    private val messagesFlow = MutableSharedFlow<AutomationsMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<AutomationsMessage> = messagesFlow

    val uiState: StateFlow<AutomationsUiState> = combine(repo.automations, pause, slots, history.history(null)) { list, p, s, h ->
        AutomationsUiState(list, p, s, h.take(HISTORY_SHOWN), canPin = surfaces.canPin())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), AutomationsUiState())

    init {
        viewModelScope.launch { pause.value = history.pause() }
        viewModelScope.launch {
            entitlements.entitlement.collect { e ->
                slots.value =
                    if (edition.ownerUnlocked) {
                        null
                    } else {
                        EntitlementRules.automationSlots(
                            e,
                            entitlements.installId(),
                            clock.nowUtcMs(),
                            AutomationLimits.FREE_SLOTS,
                        )
                    }
            }
        }
    }

    fun onEvent(event: AutomationsEvent) {
        viewModelScope.launch {
            when (event) {
                is AutomationsEvent.Toggle -> repo.save(event.a.copy(enabled = event.on))

                is AutomationsEvent.RunNow -> messagesFlow.emit(AutomationsMessage.Ran(launcher.runNow(event.id)?.record?.outcome))

                is AutomationsEvent.Delete -> {
                    repo.delete(event.id)
                    messagesFlow.emit(AutomationsMessage.Deleted(event.id))
                }

                is AutomationsEvent.Undo -> repo.restore(event.id)

                AutomationsEvent.PauseHour -> setPause(PauseState.forOneHour(clock.nowUtcMs()))

                AutomationsEvent.PauseIndefinite -> setPause(PauseState.Indefinite)

                AutomationsEvent.Resume -> setPause(PauseState.None)

                is AutomationsEvent.FromTemplate -> {
                    if (!uiState.value.canAdd) return@launch messagesFlow.emit(AutomationsMessage.NoSlots)
                    val t = Templates.byKey(event.key) ?: return@launch
                    val a = t.build(ids.newId(), event.name.take(AutomationLimits.MAX_NAME))
                    repo.save(a)
                    messagesFlow.emit(AutomationsMessage.Created(a.id))
                }

                is AutomationsEvent.Import -> import(event.text)

                AutomationsEvent.NoSlots -> messagesFlow.emit(AutomationsMessage.NoSlots)

                is AutomationsEvent.PinToHome -> surfaces.pin(event.a.id, event.a.name)
            }
        }
    }

    private suspend fun setPause(p: PauseState) {
        history.setPause(p)
        pause.value = p
        // الويدجت ومربع الإعدادات السريعة يعرضان حالة الإيقاف
        surfaces.refresh()
    }

    // الاستيراد: نعطي كل أتمتة معرّفًا جديدًا ونحترم حد الخانات
    private suspend fun import(text: String) {
        when (val r = AutomationCodec.import(text)) {
            AutomationCodec.ImportResult.Invalid -> messagesFlow.emit(AutomationsMessage.ImportInvalid)

            AutomationCodec.ImportResult.NeedsUpdate -> messagesFlow.emit(AutomationsMessage.ImportNeedsUpdate)

            is AutomationCodec.ImportResult.Ok -> {
                val free = uiState.value.slots?.let { it - repo.automations.first().size } ?: Int.MAX_VALUE
                val take = r.automations.take(free.coerceAtLeast(0))
                take.forEach { repo.save(it.copy(id = ids.newId())) }
                messagesFlow.emit(if (take.isEmpty() && r.automations.isNotEmpty()) AutomationsMessage.NoSlots else AutomationsMessage.Imported(take.size))
            }
        }
    }

    /** نص ملف المشاركة (بلا أي بيانات اعتماد). */
    fun exportText(ids: Set<String>? = null): String = AutomationCodec.export(uiState.value.items.filter { ids == null || it.id in ids })

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val HISTORY_SHOWN = 100
    }
}
