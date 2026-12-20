package com.mmlab.supercontroller.di

import com.mmlab.supercontroller.ads.AdMobInterstitialAds
import com.mmlab.supercontroller.core.control.AppLinks
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.InterstitialAds
import com.mmlab.supercontroller.crash.FileCrashLogRepository
import com.mmlab.supercontroller.links.AppLinksImpl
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
