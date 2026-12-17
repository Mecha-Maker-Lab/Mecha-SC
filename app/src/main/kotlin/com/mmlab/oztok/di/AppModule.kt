package com.mmlab.oztok.di

import com.mmlab.oztok.BuildConfig
import com.mmlab.oztok.ads.AdMobRewardedAds
import com.mmlab.oztok.core.control.AppLinks
import com.mmlab.oztok.core.domain.config.AppFeatures
import com.mmlab.oztok.core.domain.repo.CrashLogRepository
import com.mmlab.oztok.core.domain.repo.RewardedAds
import com.mmlab.oztok.crash.FileCrashLogRepository
import com.mmlab.oztok.links.AppLinksImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun appLinks(impl: AppLinksImpl): AppLinks

    @Binds abstract fun rewarded(impl: AdMobRewardedAds): RewardedAds

    @Binds abstract fun crashLog(impl: FileCrashLogRepository): CrashLogRepository

    companion object {
        @Provides @Singleton
        fun features() = AppFeatures(guestMode = BuildConfig.GUEST_MODE)
    }
}
