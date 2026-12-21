package com.mmlab.supercontroller.mika

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.automation.Speaker
import com.mmlab.supercontroller.core.control.AutoScroller
import com.mmlab.supercontroller.core.control.ControlDispatcher
import com.mmlab.supercontroller.core.control.ControlSessionService
import com.mmlab.supercontroller.core.control.GesturePerformer
import com.mmlab.supercontroller.core.domain.automation.AutomationLauncher
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.PauseState
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.mika.MikaContext
import com.mmlab.supercontroller.core.domain.mika.MikaIntent
import com.mmlab.supercontroller.core.domain.mika.MikaParser
import com.mmlab.supercontroller.core.domain.mika.Named
import com.mmlab.supercontroller.core.domain.mika.Phrase
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.text.TextNormalizer
import com.mmlab.supercontroller.designsystem.component.MikaState
import com.mmlab.supercontroller.designsystem.format.latinDigits
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** اقتراح كزر: نص ظاهر + ما يُنفَّذ عند اختياره. */
data class MikaChip(val label: String, val intent: MikaIntent, val learnFrom: String? = null, val phrase: Phrase? = null)

data class MikaUiState(
    val face: MikaState = MikaState.IDLE,
    val heard: String = "",
    val reply: String = "",
    val chips: List<MikaChip> = emptyList(),
    /** إجراء ينتظر «أكيد؟». */
    val confirm: MikaIntent? = null,
    val openStore: Boolean = false,
    val openEditor: Boolean = false,
)

/**
 * ميكا: يفهم على الجهاز (MikaParser)، ويسأل «أكيد؟» قبل ما يغيّر شيئًا خارج الشاشة
 * (الأجهزة، الأتمتة، الإيقاف)، ولا يشتري بالصوت أبدًا، ويقترح 3 عبارات حين لا يفهم ويتعلّم من الاختيار.
 */
@HiltViewModel
class MikaViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatcher: ControlDispatcher,
    private val performer: GesturePerformer,
    private val scroller: AutoScroller,
    private val automations: AutomationRepository,
    private val launcher: AutomationLauncher,
    private val history: RunHistoryRepository,
    private val entitlements: EntitlementRepository,
    private val speaker: Speaker,
    private val devices: Optional<DeviceHub>,
) : ViewModel() {
    private val state = MutableStateFlow(MikaUiState())
    val uiState: StateFlow<MikaUiState> = state.asStateFlow()
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun listening(on: Boolean) = state.update { it.copy(face = if (on) MikaState.LISTENING else MikaState.IDLE) }

    fun failedToHear() = say(context.getString(R.string.mika_not_heard), MikaState.ERROR)

    fun onText(text: String) {
        if (text.isBlank()) return
        state.update { MikaUiState(face = MikaState.THINKING, heard = text) }
        viewModelScope.launch { handle(MikaParser.parse(text, context()), text) }
    }

    fun onChip(chip: MikaChip) {
        // يتعلّم: النص الذي لم يُفهم ← العبارة التي اختارها المستخدم (على الجهاز فقط)
        if (chip.learnFrom != null && chip.phrase != null) {
            prefs.edit { putString(TextNormalizer.normalize(chip.learnFrom), chip.phrase.name) }
        }
        viewModelScope.launch { handle(chip.intent, chip.label) }
    }

    fun confirm(yes: Boolean) {
        val pending = state.value.confirm ?: return
        state.update { it.copy(confirm = null) }
        if (!yes) return say(context.getString(R.string.mika_cancelled))
        viewModelScope.launch { execute(pending) }
    }

    /** رسالة سريعة طلبها زر: يسأل «أكيد؟» قبل أي إرسال. */
    fun confirmQuickMessage(targetPackage: String, text: String) = ask(MikaIntent.QuickMessage(targetPackage, text))

    fun consumedNavigation() = state.update { it.copy(openStore = false, openEditor = false) }

    private suspend fun context(): MikaContext {
        val learned = prefs.all.mapNotNull { (k, v) -> runCatching { k to Phrase.valueOf(v as String) }.getOrNull() }.toMap()
        val apps = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { Named(it.activityInfo.packageName, it.loadLabel(context.packageManager).toString()) }
        return MikaContext(
            language = Locale.getDefault().language,
            devices = devices.getOrNull()?.devices?.first()?.map {
                Named(it.id, it.name, listOfNotNull(it.room.takeIf(String::isNotBlank)?.let { r -> "${it.name} $r" }))
            }.orEmpty(),
            apps = apps,
            automations = automations.all().map { Named(it.id, it.name) },
            learned = learned,
        )
    }

    private suspend fun handle(intent: MikaIntent, heard: String) {
        when (intent) {
            // ما يغيّر شيئًا خارج الشاشة: نسأل «أكيد؟» أولًا
            is MikaIntent.DevicePower, is MikaIntent.RunAutomation -> ask(intent)

            is MikaIntent.Simple -> if (intent.phrase == Phrase.PAUSE_AUTOMATIONS || intent.phrase == Phrase.STOP_CONTROL) ask(intent) else execute(intent)

            is MikaIntent.Unknown -> state.update {
                it.copy(
                    face = MikaState.ERROR,
                    reply = context.getString(R.string.mika_unknown),
                    chips = intent.suggestions.map { p -> MikaChip(phraseLabel(p), MikaParser.fromPhrase(p), learnFrom = heard, phrase = p) },
                )
            }

            is MikaIntent.AskWhich -> state.update {
                it.copy(
                    face = MikaState.THINKING,
                    reply = context.getString(R.string.mika_which),
                    chips = intent.candidates.map { n ->
                        MikaChip(
                            n.name,
                            if (intent.kind ==
                                MikaIntent.Kind.DEVICE
                            ) {
                                MikaIntent.DevicePower(n.id, intent.on ?: true)
                            } else {
                                MikaIntent.OpenApp(n.id)
                            },
                        )
                    },
                )
            }

            else -> execute(intent)
        }
    }

    private fun ask(intent: MikaIntent) = state.update {
        it.copy(face = MikaState.THINKING, reply = context.getString(R.string.mika_sure), confirm = intent, chips = emptyList())
    }

    @Suppress("CyclomaticComplexMethod")
    private suspend fun execute(intent: MikaIntent) {
        when (intent) {
            is MikaIntent.Control -> {
                dispatcher.onCommand(intent.command, ControlMethod.VOICE)
                done(R.string.mika_ok)
            }

            is MikaIntent.System -> if (performer.global(
                    intent.action,
                )
            ) {
                done(R.string.mika_ok)
            } else {
                say(context.getString(R.string.mika_needs_access), MikaState.ERROR)
            }

            is MikaIntent.OpenApp -> {
                val i = context.packageManager.getLaunchIntentForPackage(intent.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (i != null) {
                    context.startActivity(i)
                    done(R.string.mika_ok)
                } else {
                    say(context.getString(R.string.mika_unknown), MikaState.ERROR)
                }
            }

            is MikaIntent.DevicePower -> {
                val r = devices.getOrNull()?.power(intent.deviceId, intent.on)
                if (r is com.mmlab.supercontroller.core.domain.automation.ActionResult.Done) {
                    done(
                        R.string.mika_ok,
                    )
                } else {
                    say(context.getString(R.string.mika_device_failed), MikaState.ERROR)
                }
            }

            is MikaIntent.DeviceStatus -> {
                val d = devices.getOrNull()?.devices?.first()?.firstOrNull { it.id == intent.deviceId }
                say(
                    when (d?.on) {
                        true -> context.getString(R.string.mika_device_on, d.name)
                        false -> context.getString(R.string.mika_device_off, d.name)
                        null -> context.getString(R.string.mika_device_failed)
                    },
                )
            }

            is MikaIntent.RunAutomation -> {
                val r = launcher.runNow(intent.automationId)
                when {
                    r == null -> say(context.getString(R.string.mika_unknown), MikaState.ERROR)
                    r.tokensEmpty -> say(context.getString(R.string.mika_no_tokens), MikaState.ERROR)
                    r.record.outcome == RunOutcome.SUCCESS -> done(R.string.mika_ok)
                    else -> say(context.getString(R.string.mika_run_failed), MikaState.ERROR)
                }
            }

            is MikaIntent.Simple -> simple(intent.phrase)

            // مشاركة النص مع التطبيق المختار؛ المستخدم يضغط «إرسال» فيه بنفسه
            is MikaIntent.QuickMessage -> {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, intent.text)
                    .setPackage(intent.targetPackage).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching {
                        context.startActivity(send)
                    }.isSuccess
                ) {
                    done(R.string.mika_ok)
                } else {
                    say(context.getString(R.string.mika_unknown), MikaState.ERROR)
                }
            }

            is MikaIntent.CreateAutomation -> {
                say(context.getString(R.string.mika_create))
                state.update { it.copy(openEditor = true) }
            }

            MikaIntent.PurchaseNotByVoice -> {
                say(context.getString(R.string.mika_no_voice_purchase))
                state.update { it.copy(openStore = true) }
            }

            is MikaIntent.Faq, is MikaIntent.AskWhich, is MikaIntent.Unknown -> Unit
        }
    }

    private suspend fun simple(p: Phrase) {
        when (p) {
            Phrase.BALANCE -> {
                val left = entitlements.leaseRemaining()
                say(
                    if (left ==
                        null
                    ) {
                        context.getString(R.string.mika_balance_unlimited)
                    } else {
                        context.resources.getQuantityString(R.plurals.mika_balance, left, left).latinDigits()
                    },
                )
            }

            Phrase.PAUSE_AUTOMATIONS -> {
                history.setPause(PauseState(indefinite = true))
                done(R.string.mika_paused)
            }

            Phrase.RESUME_AUTOMATIONS -> {
                history.setPause(PauseState())
                done(R.string.mika_resumed)
            }

            Phrase.START_CONTROL -> {
                ControlSessionService.start(context)
                done(R.string.mika_ok)
            }

            Phrase.STOP_CONTROL -> {
                ControlSessionService.stop(context)
                done(R.string.mika_ok)
            }

            Phrase.AUTO_SCROLL -> {
                scroller.toggle()
                done(R.string.mika_ok)
            }

            else -> execute(MikaParser.fromPhrase(p))
        }
    }

    private suspend fun done(res: Int) = say(context.getString(res), MikaState.SUCCESS)

    private fun say(text: String, face: MikaState = MikaState.IDLE) {
        state.update { it.copy(face = face, reply = text, chips = emptyList()) }
        viewModelScope.launch { speaker.speak(text) }
    }

    private fun phraseLabel(p: Phrase): String = context.getString(
        when (p) {
            Phrase.NEXT -> R.string.mp_next
            Phrase.PREVIOUS -> R.string.mp_previous
            Phrase.PLAY_PAUSE -> R.string.mp_play_pause
            Phrase.LIKE -> R.string.mp_like
            Phrase.SAVE -> R.string.mp_save
            Phrase.COMMENTS -> R.string.mp_comments
            Phrase.SHARE -> R.string.mp_share
            Phrase.SEEK_FORWARD -> R.string.mp_seek_forward
            Phrase.SEEK_BACK -> R.string.mp_seek_back
            Phrase.BACK -> R.string.mp_back
            Phrase.HOME -> R.string.mp_home
            Phrase.BALANCE -> R.string.mp_balance
            Phrase.PAUSE_AUTOMATIONS -> R.string.mp_pause
            Phrase.RESUME_AUTOMATIONS -> R.string.mp_resume
            Phrase.START_CONTROL -> R.string.mp_start
            Phrase.STOP_CONTROL -> R.string.mp_stop
            Phrase.AUTO_SCROLL -> R.string.mp_auto_scroll
        },
    )

    private companion object {
        const val PREFS = "mika_learned"
    }
}
