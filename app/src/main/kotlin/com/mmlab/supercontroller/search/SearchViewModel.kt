package com.mmlab.supercontroller.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.mika.MikaIntent
import com.mmlab.supercontroller.core.domain.mika.MikaParser
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.feature.settings.SettingsPage
import com.mmlab.supercontroller.mika.HearFailure
import com.mmlab.supercontroller.mika.HearSink
import com.mmlab.supercontroller.mika.MikaContextSource
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** وجهة نتيجة بحث. */
sealed interface SearchTarget {
    data object Control : SearchTarget
    data object Automations : SearchTarget
    data object Store : SearchTarget
    data object Settings : SearchTarget
    data object Readiness : SearchTarget
    data object Devices : SearchTarget
    data object Driving : SearchTarget
    data object Gamepad : SearchTarget
    data object UnderZero : SearchTarget
    data object NewAutomation : SearchTarget
    data object Mika : SearchTarget
    data class Page(val page: SettingsPage) : SearchTarget
    data class Method(val method: ControlMethod) : SearchTarget
    data class Automation(val id: String) : SearchTarget
}

/** إعداد يُشغَّل ويُطفأ من نتيجة البحث مباشرة. */
enum class QuickSetting(val title: Int) {
    POWER(R.string.search_set_power),
    BUBBLE(R.string.search_set_bubble),
    HAPTICS(R.string.search_set_haptics),
    UI_SOUNDS(R.string.search_set_ui_sounds),
    COMMAND_SOUND(R.string.search_set_command_sound),
    CONTRAST(R.string.search_set_contrast),
    PRO(R.string.search_set_pro),
    ;

    fun isOn(s: Settings): Boolean = when (this) {
        POWER -> s.enabled
        BUBBLE -> s.mikaBubble
        HAPTICS -> s.haptics
        UI_SOUNDS -> s.uiSounds
        COMMAND_SOUND -> s.commandSound
        CONTRAST -> s.highContrast
        PRO -> s.proMode
    }
}

data class SearchUiState(
    val query: String = "",
    val listening: Boolean = false,
    val message: Int? = null,
    /** الجملة مفهومة كأمر يمكن تنفيذه بلمسة. */
    val command: String? = null,
    val settings: Settings = Settings(),
    val automations: List<Automation> = emptyList(),
)

@HiltViewModel
class SearchViewModel @Inject constructor(repo: AutomationRepository, private val settings: SettingsRepository, private val known: MikaContextSource) :
    ViewModel(),
    HearSink {
    private data class Input(val query: String = "", val listening: Boolean = false, val message: Int? = null, val command: String? = null)

    private val input = MutableStateFlow(Input())

    val uiState: StateFlow<SearchUiState> = combine(input, settings.settings, repo.automations) { i, s, a ->
        SearchUiState(i.query, i.listening, i.message, i.command, s, a)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), SearchUiState())

    fun onQuery(text: String) {
        input.update { Input(query = text) }
        if (text.isBlank()) return
        viewModelScope.launch {
            val intent = MikaParser.parse(text, known.current())
            // الأسئلة والمجهول ليست أوامر جاهزة؛ تبقى نتائج بحث فقط
            val runnable =
                intent !is MikaIntent.Unknown && intent !is MikaIntent.AskWhich && intent !is MikaIntent.Faq && intent !is MikaIntent.CreateAutomation
            if (runnable) input.update { if (it.query == text) it.copy(command = text) else it }
        }
    }

    /** فتح المستخدم نتيجة أو نفّذ أمرًا: نحفظ ما كتبه في سجل هذا الهاتف. */
    fun remember() {
        val q = input.value.query.trim()
        if (q.isNotEmpty()) viewModelScope.launch { settings.apply(SettingsChange.RecentSearch(q)) }
    }

    fun clearRecent() {
        viewModelScope.launch { settings.apply(SettingsChange.RecentSearch(null)) }
    }

    fun toggle(q: QuickSetting, on: Boolean) {
        viewModelScope.launch {
            when (q) {
                QuickSetting.POWER -> settings.setEnabled(on)
                QuickSetting.BUBBLE -> settings.apply(SettingsChange.MikaBubble(on))
                QuickSetting.HAPTICS -> settings.setHaptics(on)
                QuickSetting.UI_SOUNDS -> settings.apply(SettingsChange.UiSounds(on))
                QuickSetting.COMMAND_SOUND -> settings.setCommandSound(on)
                QuickSetting.CONTRAST -> settings.apply(SettingsChange.HighContrast(on))
                QuickSetting.PRO -> settings.apply(SettingsChange.ProMode(on))
            }
        }
    }

    override fun listening(on: Boolean) = input.update { it.copy(listening = on, message = null) }

    override fun hearing(text: String) = input.update { it.copy(query = text) }

    override fun onText(text: String) = onQuery(text)

    override fun onlineNotice() = input.update { it.copy(message = R.string.mika_online_notice) }

    override fun failedToHear(why: HearFailure) = input.update {
        it.copy(
            message = when (why) {
                HearFailure.NOT_HEARD -> R.string.mika_not_heard
                HearFailure.NO_INTERNET -> R.string.mika_needs_internet
                HearFailure.NO_SERVICE -> R.string.mika_no_speech_service
                HearFailure.NO_PERMISSION -> R.string.mika_mic_needed
            },
        )
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
