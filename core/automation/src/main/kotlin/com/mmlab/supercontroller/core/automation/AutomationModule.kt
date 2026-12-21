package com.mmlab.supercontroller.core.automation

import com.mmlab.supercontroller.core.domain.automation.ActionExecutor
import com.mmlab.supercontroller.core.domain.automation.AutomationLauncher
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.AutomationRunner
import com.mmlab.supercontroller.core.domain.automation.AutomationSurfaces
import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.automation.Delayer
import com.mmlab.supercontroller.core.domain.automation.IdGenerator
import com.mmlab.supercontroller.core.domain.automation.RunHistoryRepository
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AutomationModule {
    @Binds abstract fun executor(impl: ActionExecutorImpl): ActionExecutor

    @Binds abstract fun launcher(impl: AutomationHub): AutomationLauncher

    @Binds abstract fun surfaces(impl: AndroidAutomationSurfaces): AutomationSurfaces

    // وحدة الأجهزة تربطه حين تكون موجودة؛ بدونها تعود إجراءات الأجهزة «غير متاح»
    @BindsOptionalOf abstract fun deviceHub(): DeviceHub

    companion object {
        @Provides @Singleton
        fun runner(
            repo: AutomationRepository,
            history: RunHistoryRepository,
            wallet: TokenWallet,
            executor: ActionExecutor,
            delayer: Delayer,
            clock: Clock,
            ids: IdGenerator,
        ): AutomationRunner = AutomationRunner(repo, history, wallet, executor, delayer, clock, ids)
    }
}
