package com.mmlab.supercontroller.di

import android.util.Base64
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.ads.AdMobInterstitialAds
import com.mmlab.supercontroller.core.control.AppLinks
import com.mmlab.supercontroller.core.control.wake.WakeWordStore
import com.mmlab.supercontroller.core.data.monetization.EntitlementStore
import com.mmlab.supercontroller.core.domain.control.HeadEyeModule
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.SpendResult
import com.mmlab.supercontroller.core.domain.monetization.TokenWallet
import com.mmlab.supercontroller.core.domain.repo.CrashLogRepository
import com.mmlab.supercontroller.core.domain.repo.InterstitialAds
import com.mmlab.supercontroller.core.domain.sync.SyncConfig
import com.mmlab.supercontroller.core.domain.wake.WakeWordTrainer
import com.mmlab.supercontroller.crash.FileCrashLogRepository
import com.mmlab.supercontroller.links.AppLinksImpl
import com.mmlab.supercontroller.play.HeadEyeInstaller
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun appLinks(impl: AppLinksImpl): AppLinks

    @Binds abstract fun interstitial(impl: AdMobInterstitialAds): InterstitialAds

    @Binds abstract fun crashLog(impl: FileCrashLogRepository): CrashLogRepository

    @Binds abstract fun headEyeModule(impl: HeadEyeInstaller): HeadEyeModule

    @Binds abstract fun wakeWordTrainer(impl: WakeWordStore): WakeWordTrainer

    companion object {
        // المفتاح العام للتحقق من استحقاقات الخادم الموقَّعة (Ed25519)
        @Provides
        @Named("entitlementPublicKey")
        fun entitlementKey(): ByteArray = runCatching { Base64.decode(BuildConfig.ENTITLEMENT_PUBLIC_KEY, Base64.DEFAULT) }.getOrDefault(ByteArray(0))

        @Provides
        fun syncConfig(): SyncConfig = SyncConfig(BuildConfig.GOOGLE_WEB_CLIENT_ID)

        // المحفظة: نسخة المالك بلا حدود؛ نسخة المتجر إيجار موقّع أو المنحة اليومية المجانية
        @Provides
        fun wallet(store: EntitlementStore, edition: Edition): TokenWallet = if (edition.ownerUnlocked) TokenWallet { SpendResult.Unlimited } else store
    }
}
