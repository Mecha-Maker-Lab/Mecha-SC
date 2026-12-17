package com.mmlab.oztok.core.data.di

import com.mmlab.oztok.core.data.AppScope
import com.mmlab.oztok.core.data.Clock
import com.mmlab.oztok.core.data.auth.FirebaseAuthRepository
import com.mmlab.oztok.core.data.balance.DataStoreLedgerStore
import com.mmlab.oztok.core.data.balance.LedgerBalanceRepository
import com.mmlab.oztok.core.data.balance.LedgerStore
import com.mmlab.oztok.core.data.balance.SyncScheduler
import com.mmlab.oztok.core.data.balance.WorkManagerSyncScheduler
import com.mmlab.oztok.core.data.plan.RemoteConfigPlanRepository
import com.mmlab.oztok.core.data.server.FirebaseServerApi
import com.mmlab.oztok.core.data.server.ServerApi
import com.mmlab.oztok.core.data.settings.DataStoreSettingsRepository
import com.mmlab.oztok.core.domain.repo.AuthRepository
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.PlanRepository
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds abstract fun balance(impl: LedgerBalanceRepository): BalanceRepository
    @Binds abstract fun plans(impl: RemoteConfigPlanRepository): PlanRepository
    @Binds abstract fun auth(impl: FirebaseAuthRepository): AuthRepository
    @Binds abstract fun server(impl: FirebaseServerApi): ServerApi
    @Binds abstract fun ledgerStore(impl: DataStoreLedgerStore): LedgerStore
    @Binds abstract fun syncScheduler(impl: WorkManagerSyncScheduler): SyncScheduler

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides fun clock(): Clock = Clock { System.currentTimeMillis() }
    }
}
