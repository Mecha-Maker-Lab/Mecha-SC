package com.mmlab.mechasm.di

import com.mmlab.mechasm.ads.AdMobInterstitialAds
import com.mmlab.mechasm.core.control.AppLinks
import com.mmlab.mechasm.core.domain.repo.CrashLogRepository
import com.mmlab.mechasm.core.domain.repo.InterstitialAds
import com.mmlab.mechasm.crash.FileCrashLogRepository
import com.mmlab.mechasm.links.AppLinksImpl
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
