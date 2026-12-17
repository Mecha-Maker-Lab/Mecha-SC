package com.mmlab.oztok.core.control

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** نطاق التحكم على الخيط الرئيسي الفوري: الضغطة تُعالج وتُنفّذ إيماءتها في نفس دورة الحدث. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ControlScope

@Module
@InstallIn(SingletonComponent::class)
object ControlModule {
    @Provides @Singleton @ControlScope
    fun controlScope(main: MainCoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + main.immediate)
}
