package com.mmlab.supercontroller.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.control.ButtonTestEvent
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingKey
import com.mmlab.supercontroller.core.domain.control.BindingRepository
import com.mmlab.supercontroller.core.domain.control.Bindings
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.control.HeadEyeModule
import com.mmlab.supercontroller.core.domain.control.ModuleState
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MethodUiState(
    val method: ControlMethod = ControlMethod.BLUETOOTH_MEDIA,
    val enabled: Boolean = false,
    /** الربط الحالي لهذه الطريقة (الافتراضي مدموجًا مع تعديلات المستخدم). */
    val bindings: List<Pair<BindingKey, Assignment>> = emptyList(),
    val testing: Boolean = false,
    val lastTest: ButtonTestEvent? = null,
    /** وضع التعلّم: الزر الذي ضُغط وننتظر اختيار عمله. */
    val learning: BindingKey? = null,
    val autoScrollAfterEnd: Boolean = true,
    val autoScrollSeconds: Int = 15,
    /** وحدة الرأس والعين (تُنزَّل عند الطلب) وحجمها التقريبي. */
    val module: ModuleState = ModuleState.NotInstalled,
    val moduleSizeMb: Int = 0,
)

sealed interface MethodEvent {
    data class SetEnabled(val on: Boolean) : MethodEvent
    data class SetTesting(val on: Boolean) : MethodEvent
    data object Learn : MethodEvent
    data class Assign(val key: BindingKey, val assignment: Assignment?) : MethodEvent
    data object CancelLearn : MethodEvent
    data object Reset : MethodEvent
    data class AutoScroll(val afterEnd: Boolean, val seconds: Int) : MethodEvent
    data object InstallModule : MethodEvent
}

/** شاشة إعداد طريقة تحكم: الربط الافتراضي، منطقة الاختبار، وضع التعلّم، والشرح. */
@HiltViewModel
class MethodViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val settings: SettingsRepository,
    private val bindings: BindingRepository,
    private val bus: ControlBus,
    private val headEye: HeadEyeModule,
) : ViewModel() {
    private val method = handle.get<String>(ARG)?.let { runCatching { ControlMethod.valueOf(it) }.getOrNull() } ?: ControlMethod.BLUETOOTH_MEDIA
    private val local = MutableStateFlow(MethodUiState(method = method))

    val uiState: StateFlow<MethodUiState> = combine(local, settings.settings, bindings.overrides, headEye.state) { l, s, o, m ->
        l.copy(
            module = m,
            moduleSizeMb = headEye.sizeMb,
            enabled = method in s.enabledMethods,
            bindings = Bindings.merge(DefaultBindings.all, o).filterKeys { it.method == method }.toList()
                .sortedWith(compareBy({ it.first.key }, { it.first.press.ordinal })),
            autoScrollAfterEnd = s.autoScrollAfterEnd,
            autoScrollSeconds = s.autoScrollSeconds,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), MethodUiState(method = method))

    init {
        // أحداث منطقة الاختبار لهذه الطريقة فقط
        viewModelScope.launch {
            bus.buttonTestEvents.collect { e ->
                if (e.input.method == method) local.value = local.value.copy(lastTest = e)
            }
        }
    }

    fun onEvent(event: MethodEvent) {
        when (event) {
            is MethodEvent.SetEnabled -> viewModelScope.launch { settings.setMethodEnabled(method, event.on) }

            MethodEvent.InstallModule -> headEye.install()

            is MethodEvent.SetTesting -> {
                bus.setButtonTestMode(event.on)
                local.value = local.value.copy(testing = event.on, lastTest = null, learning = null)
            }

            MethodEvent.Learn -> local.value.lastTest?.let { t ->
                local.value = local.value.copy(learning = BindingKey(t.input.method, t.input.key, t.input.press))
            }

            is MethodEvent.Assign -> viewModelScope.launch {
                bindings.set(event.key, event.assignment)
                local.value = local.value.copy(learning = null)
            }

            MethodEvent.CancelLearn -> local.value = local.value.copy(learning = null)

            MethodEvent.Reset -> viewModelScope.launch { bindings.reset() }

            is MethodEvent.AutoScroll -> viewModelScope.launch { settings.apply(SettingsChange.AutoScroll(event.afterEnd, event.seconds)) }
        }
    }

    // الخروج من الشاشة يطفئ وضع الاختبار كي لا تبقى الأزرار معطلة عن عملها
    override fun onCleared() {
        bus.setButtonTestMode(false)
    }

    companion object {
        const val ARG = "method"
        private const val STOP_TIMEOUT = 5_000L
    }
}
