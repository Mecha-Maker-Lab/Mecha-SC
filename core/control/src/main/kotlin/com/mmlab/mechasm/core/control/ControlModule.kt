package com.mmlab.mechasm.core.control

import com.mmlab.mechasm.core.control.voice.VoiceStore
import com.mmlab.mechasm.core.domain.voice.VoiceTrainer
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob

/** نطاق التحكم على الخيط الرئيسي الفوري: الضغطة تُعالج وتُنفّذ إيماءتها في نفس دورة الحدث. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ControlScope

@Module
@InstallIn(SingletonComponent::class)
abstract class ControlModule {
    @Binds abstract fun voiceTrainer(impl: VoiceStore): VoiceTrainer

    companion object {
        @Provides @Singleton @ControlScope
        fun controlScope(main: MainCoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + main.immediate)
    }
}
