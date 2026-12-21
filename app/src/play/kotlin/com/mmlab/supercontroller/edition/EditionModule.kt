package com.mmlab.supercontroller.edition

import com.mmlab.supercontroller.billing.AdMobRewardedAds
import com.mmlab.supercontroller.billing.PlayStoreGateway
import com.mmlab.supercontroller.core.domain.devices.CloudApi
import com.mmlab.supercontroller.core.domain.edition.Edition
import com.mmlab.supercontroller.core.domain.monetization.RewardedAds
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import com.mmlab.supercontroller.core.domain.monetization.StoreGateway
import com.mmlab.supercontroller.core.domain.sync.AccountLinker
import com.mmlab.supercontroller.server.FirebaseAccountLinker
import com.mmlab.supercontroller.server.FirebaseCloudApi
import com.mmlab.supercontroller.server.FirebaseServerApi
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** نسخة المتجر: لا شيء مفتوح محليًا؛ الاستحقاقات تأتي موقّعة من الخادم فقط. */
@Module
@InstallIn(SingletonComponent::class)
abstract class EditionModule {
    @Binds abstract fun store(impl: PlayStoreGateway): StoreGateway

    @Binds abstract fun rewarded(impl: AdMobRewardedAds): RewardedAds

    @Binds abstract fun server(impl: FirebaseServerApi): ServerApi

    @Binds abstract fun linker(impl: FirebaseAccountLinker): AccountLinker

    @Binds abstract fun cloud(impl: FirebaseCloudApi): CloudApi

    companion object {
        @Provides
        fun edition(): Edition = object : Edition {
            override val ownerUnlocked: Boolean = false
        }
    }
}
