package com.mmlab.mechasm.core.control.voice

import android.content.Context
import com.mmlab.mechasm.core.control.ControlScope
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.di.DefaultDispatcher
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import com.mmlab.mechasm.core.domain.voice.Mfcc
import com.mmlab.mechasm.core.domain.voice.SpeechSegmenter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn

/**
 * يستمع للأوامر على الهاتف فقط: يقارن كل كلمة قصيرة بتسجيلات المستخدم ثم يتركها.
 * الصوت لا يُحفظ ولا يُرسل، والميكروفون مفتوح ما دام [listen] يعمل فقط.
 */
@Singleton
class VoiceListener @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: VoiceStore,
    private val mic: MicSource,
    settings: SettingsRepository,
    @DefaultDispatcher private val compute: CoroutineDispatcher,
    @ControlScope scope: CoroutineScope,
) {
    private val chosen: StateFlow<Boolean> = settings.settings.map { ControlMethod.VOICE in it.enabledMethods }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** الطريقة مفعّلة، والإذن ممنوح، وتعلّم كلمة واحدة على الأقل. */
    fun available(): Boolean = chosen.value && MicSource.granted(context) && store.matcher().ready

    suspend fun listen(onCommand: (Command) -> Unit) {
        val matcher = store.matcher()
        if (!matcher.ready) return
        val segmenter = SpeechSegmenter()
        mic.frames().mapNotNull(segmenter::onFrame)
            .mapNotNull { matcher.match(Mfcc.of(it)) }
            .flowOn(compute)
            .collect { onCommand(it) }
    }
}
