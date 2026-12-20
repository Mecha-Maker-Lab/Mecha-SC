package com.mmlab.supercontroller.core.data.di

import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.data.ads.DataStoreAdBreakRepository
import com.mmlab.supercontroller.core.data.settings.DataStoreSettingsRepository
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds abstract fun adBreaks(impl: DataStoreAdBreakRepository): AdBreakRepository

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
    }
}
