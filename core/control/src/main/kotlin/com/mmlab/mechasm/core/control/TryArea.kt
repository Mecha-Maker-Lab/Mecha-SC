package com.mmlab.mechasm.core.control

import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** فيديوهات التدريب داخل التطبيق كما غيّرتها ضغطات المستخدم. [last] آخر ما وصل. */
data class TryState(val index: Int = 0, val liked: Boolean = false, val playing: Boolean = true, val last: TryEvent? = null) {
    fun on(event: TryEvent): TryState = when (event.command) {
        Command.NEXT -> TryState(index + 1)
        Command.PREVIOUS -> TryState((index - 1).coerceAtLeast(0))
        Command.LIKE -> copy(liked = !liked)
        Command.PLAY_PAUSE -> copy(playing = !playing)
        else -> this
    }.copy(last = event)
}

/** منطقة التجربة: المستخدم يضغط زره الحقيقي ويرى أثره على فيديو تدريب، قبل أن يفتح أي تطبيق. */
class TryArea @Inject constructor(private val bus: ControlBus, private val settings: SettingsRepository, private val launcher: SocialLauncher) {
    private val current = MutableStateFlow(TryState())
    val state: StateFlow<TryState> = current.asStateFlow()

    /** يعمل حتى يُلغى (مغادرة الشاشة)، وعندها تعود الأزرار لعملها. */
    suspend fun run(method: ControlMethod) {
        if (method in ControlSessionService.METHODS) launcher.startSession()
        bus.setTrying(method)
        try {
            coroutineScope {
                launch { bus.tryEvents.collect { e -> current.update { it.on(e) } } }
                if (method == ControlMethod.AUTO_SCROLL) launch { scroll() }
            }
        } finally {
            bus.setTrying(null)
        }
    }

    // الانتظار هنا أقصر من الفاصل الحقيقي إن كان طويلًا، كي يرى المستخدم الحركة بسرعة
    private suspend fun scroll() = settings.settings.map { it.autoScrollSeconds.coerceAtMost(MAX_WAIT_S) }.distinctUntilChanged().collectLatest { seconds ->
        while (true) {
            delay(seconds * MS)
            bus.emitTry(TryEvent(null, Command.NEXT))
        }
    }

    private companion object {
        const val MAX_WAIT_S = 4
        const val MS = 1000L
    }
}
