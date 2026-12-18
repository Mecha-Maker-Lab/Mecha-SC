package com.mmlab.oztok.di

import com.mmlab.oztok.ads.AdMobInterstitialAds
import com.mmlab.oztok.core.control.AppLinks
import com.mmlab.oztok.core.domain.repo.CrashLogRepository
import com.mmlab.oztok.core.domain.repo.InterstitialAds
import com.mmlab.oztok.crash.FileCrashLogRepository
import com.mmlab.oztok.links.AppLinksImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun appLinks(impl: AppLinksImpl): AppLinks

    @Binds abstract fun interstitial(impl: AdMobInterstitialAds): InterstitialAds

    @Binds abstract fun crashLog(impl: FileCrashLogRepository): CrashLogRepository
}
