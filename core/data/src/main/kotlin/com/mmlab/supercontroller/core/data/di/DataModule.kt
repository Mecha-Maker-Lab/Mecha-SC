package com.mmlab.supercontroller.core.data.di

import android.content.Context
import androidx.room.Room
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.data.ads.DataStoreAdBreakRepository
import com.mmlab.supercontroller.core.data.automation.RoomAutomationRepository
import com.mmlab.supercontroller.core.data.automation.RoomCommandStatsRepository
import com.mmlab.supercontroller.core.data.automation.RoomRunHistoryRepository
import com.mmlab.supercontroller.core.data.control.DataStoreBindingRepository
import com.mmlab.supercontroller.core.data.db.AppDatabase
import com.mmlab.supercontroller.core.data.monetization.DefaultAdsPolicy
import com.mmlab.supercontroller.core.data.monetization.EntitlementStore
import com.mmlab.supercontroller.core.data.security.TinkCredentialStore
import com.mmlab.supercontroller.core.data.settings.DataStoreSettingsRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.Delayer
import com.mmlab.supercontroller.core.domain.automation.IdGenerator
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.control.BindingRepository
import com.mmlab.supercontroller.core.domain.control.BindingSource
import com.mmlab.supercontroller.core.domain.di.DefaultDispatcher
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.CommandStatsRepository
import com.mmlab.supercontroller.core.domain.repo.CredentialRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds abstract fun adBreaks(impl: DataStoreAdBreakRepository): AdBreakRepository

    @Binds abstract fun automations(impl: RoomAutomationRepository): AutomationRepository

    @Binds abstract fun history(impl: RoomRunHistoryRepository): RunHistoryRepository

    @Binds abstract fun stats(impl: RoomCommandStatsRepository): CommandStatsRepository

    @Binds abstract fun credentials(impl: TinkCredentialStore): CredentialRepository

    @Binds abstract fun bindings(impl: DataStoreBindingRepository): BindingRepository

    @Binds abstract fun bindingSource(impl: DataStoreBindingRepository): BindingSource

    @Binds abstract fun wallet(impl: EntitlementStore): TokenWallet

    @Binds abstract fun adsPolicy(impl: DefaultAdsPolicy): AdsPolicy

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

        // قاعدة البيانات: أي تغيير مستقبلي في المخطط يحتاج ترحيلًا مختبرًا، فلا نسمح بالمسح الصامت
        @Provides @Singleton
        fun database(@ApplicationContext context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()

        @Provides fun clock(): Clock = Clock { System.currentTimeMillis() }

        @Provides fun ids(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

        @Provides fun delayer(): Delayer = Delayer { delay(it * 1000L) }
    }
}
