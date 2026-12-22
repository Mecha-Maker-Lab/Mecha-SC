package com.mmlab.mechasm.core.data.di

import com.mmlab.mechasm.core.data.AppScope
import com.mmlab.mechasm.core.data.ads.DataStoreBalanceRepository
import com.mmlab.mechasm.core.data.control.DataStoreBindingRepository
import com.mmlab.mechasm.core.data.settings.DataStoreSettingsRepository
import com.mmlab.mechasm.core.domain.control.BindingRepository
import com.mmlab.mechasm.core.domain.control.BindingSource
import com.mmlab.mechasm.core.domain.di.DefaultDispatcher
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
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

    @Binds abstract fun balance(impl: DataStoreBalanceRepository): BalanceRepository

    @Binds abstract fun bindings(impl: DataStoreBindingRepository): BindingRepository

    @Binds abstract fun bindingSource(impl: DataStoreBindingRepository): BindingSource

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
    }
}
