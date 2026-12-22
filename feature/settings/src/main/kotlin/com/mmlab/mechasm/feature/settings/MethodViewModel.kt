package com.mmlab.mechasm.feature.settings

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.mechasm.core.control.TryArea
import com.mmlab.mechasm.core.control.TryState
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.control.Bindings
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.DefaultBindings
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import com.mmlab.mechasm.core.domain.voice.EnrollResult
import com.mmlab.mechasm.core.domain.voice.VoiceTrainer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** الأوامر الصوتية: عدد تسجيلات كل كلمة، وأيها يُسجَّل الآن، ونتيجة آخر تسجيل. */
data class VoiceUi(val samples: Map<Command, Int> = emptyMap(), val recording: Command? = null, val last: EnrollResult? = null)

data class MethodUiState(
    val method: ControlMethod = ControlMethod.VOLUME_BUTTONS,
    val enabled: Boolean = false,
    /** عمل الضغطات الأربع على كل الأزرار الرئيسية؛ فارغ ⇒ طريقة بلا أزرار. */
    val presses: Map<PressType, Command?> = emptyMap(),
    /** أزرار غيّرها المستخدم وحدها. */
    val custom: Map<BindingKey, Command?> = emptyMap(),
    val feed: TryState = TryState(),
    val autoScrollSeconds: Int = Settings.AUTO_SCROLL_DEFAULT,
    val voice: VoiceUi = VoiceUi(),
)

sealed interface MethodEvent {
    data class SetEnabled(val on: Boolean) : MethodEvent

    /** الشاشة ظاهرة والطريقة مفعّلة: ضغطات المستخدم تحرّك فيديو التدريب. */
    data class Trying(val on: Boolean) : MethodEvent

    /** عمل ضغطة على كل الأزرار الرئيسية معًا. */
    data class AssignPress(val press: PressType, val command: Command?) : MethodEvent

    /** عمل زر واحد بعينه. */
    data class AssignKey(val key: BindingKey, val command: Command?) : MethodEvent
    data object Reset : MethodEvent
    data class AutoScroll(val seconds: Int) : MethodEvent
    data class Record(val command: Command) : MethodEvent
    data class Forget(val command: Command) : MethodEvent
}

/** شاشة طريقة تحكم: تشغيلها، وتجربتها، وتغيير عمل الضغطات. */
@HiltViewModel
class MethodViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val settings: SettingsRepository,
    private val bindings: BindingRepository,
    private val tryArea: TryArea,
    private val trainer: VoiceTrainer,
) : ViewModel() {
    private val method = ControlMethod.entries.firstOrNull { it.name == handle.get<String>(ARG) } ?: ControlMethod.VOLUME_BUTTONS
    private val voice = MutableStateFlow(VoiceUi())
    private var trying: Job? = null

    val uiState: StateFlow<MethodUiState> =
        combine(settings.settings, bindings.overrides, tryArea.state, voice, trainer.samples) { s, o, feed, v, samples ->
            val presses = DefaultBindings.presses(method, Bindings.merge(DefaultBindings.all, o))
            MethodUiState(
                method = method,
                enabled = method in s.enabledMethods,
                presses = presses,
                custom = customOf(o, presses),
                feed = feed,
                autoScrollSeconds = s.autoScrollSeconds,
                voice = v.copy(samples = samples),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), MethodUiState(method = method))

    // ما يطابق الضغطات العامة لا يحتاج سطرًا وحده
    private fun customOf(overrides: Map<BindingKey, Command?>, presses: Map<PressType, Command?>): Map<BindingKey, Command?> {
        val main = DefaultBindings.mainKeys(method)
        return overrides.filter { (k, v) -> k.method == method && !(k.key in main && presses[k.press] == v) }
    }

    fun onEvent(event: MethodEvent) {
        if (event is MethodEvent.Trying) return setTrying(event.on)
        viewModelScope.launch {
            when (event) {
                is MethodEvent.SetEnabled -> settings.apply(SettingsChange.Method(method, event.on))
                is MethodEvent.AssignPress -> DefaultBindings.mainKeys(method).forEach { bindings.set(BindingKey(method, it, event.press), event.command) }
                is MethodEvent.AssignKey -> bindings.set(event.key, event.command)
                MethodEvent.Reset -> bindings.reset(method)
                is MethodEvent.AutoScroll -> settings.apply(SettingsChange.AutoScroll(event.seconds))
                is MethodEvent.Record -> record(event.command)
                is MethodEvent.Forget -> trainer.forget(event.command)
                is MethodEvent.Trying -> Unit
            }
        }
    }

    private suspend fun record(command: Command) {
        if (voice.value.recording != null) return
        voice.value = VoiceUi(recording = command)
        val result = trainer.record(command)
        voice.update { it.copy(recording = null, last = result) }
        // أول كلمة جاهزة: الخدمة تبدأ الاستماع لتجربتها فورًا
        if (trying != null) setTrying(true)
    }

    private fun setTrying(on: Boolean) {
        trying?.cancel()
        trying = if (on) viewModelScope.launch { tryArea.run(method) } else null
    }

    companion object {
        const val ARG = "method"
        private const val STOP_TIMEOUT = 5_000L
    }
}
