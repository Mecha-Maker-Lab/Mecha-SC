package com.mmlab.supercontroller.di

import com.mmlab.supercontroller.ads.AdMobInterstitialAds
import com.mmlab.supercontroller.core.control.AppLinks
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.InterstitialAds
import com.mmlab.supercontroller.crash.FileCrashLogRepository
import com.mmlab.supercontroller.links.AppLinksImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import android.util.Base64
import com.mmlab.supercontroller.BuildConfig
import javax.inject.Named
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun appLinks(impl: AppLinksImpl): AppLinks

    @Binds abstract fun interstitial(impl: AdMobInterstitialAds): InterstitialAds

    @Binds abstract fun crashLog(impl: FileCrashLogRepository): CrashLogRepository

    companion object {
        // المفتاح العام للتحقق من استحقاقات الخادم الموقَّعة (Ed25519)
        @Provides @Named("entitlementPublicKey")
        fun entitlementKey(): ByteArray =
            runCatching { Base64.decode(BuildConfig.ENTITLEMENT_PUBLIC_KEY, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
    }
}
