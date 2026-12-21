package com.mmlab.supercontroller.core.sync

import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.sync.RemoteStore
import com.mmlab.supercontroller.core.domain.sync.SyncController
import com.mmlab.supercontroller.core.domain.sync.SyncEngine
import com.mmlab.supercontroller.core.domain.sync.SyncSection
import com.mmlab.supercontroller.core.domain.sync.SyncStateStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

/** ربط المزامنة: Drive الحقيقي، والأقسام الأساسية (الأجهزة تسجّل قسمها من وحدتها). */
@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {
    @Binds abstract fun remote(impl: DriveRemoteStore): RemoteStore

    @Binds abstract fun http(impl: UrlConnectionHttp): DriveHttp

    @Binds abstract fun tokens(impl: GoogleAuth): TokenSource

    @Binds abstract fun state(impl: SyncStore): SyncStateStore

    @Binds abstract fun controller(impl: SyncControllerImpl): SyncController

    @Binds @IntoSet
    abstract fun automations(impl: AutomationsSection): SyncSection

    @Binds @IntoSet
    abstract fun bindings(impl: BindingsSection): SyncSection

    @Binds @IntoSet
    abstract fun settings(impl: SettingsSection): SyncSection

    companion object {
        @Provides @Singleton
        fun engine(sections: Set<@JvmSuppressWildcards SyncSection>, remote: RemoteStore, state: SyncStateStore, clock: Clock): SyncEngine =
            SyncEngine(sections, remote, state, clock::nowUtcMs)
    }
}
