package com.mmlab.mechasm.edition

import com.mmlab.mechasm.ads.AdMobRewardedAds
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.RewardedAds
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** نسخة المتجر: الرصيد يُجدَّد بالإعلانات. */
@Module
@InstallIn(SingletonComponent::class)
abstract class EditionModule {
    @Binds abstract fun rewarded(impl: AdMobRewardedAds): RewardedAds

    companion object {
        @Provides
        fun edition(): Edition = object : Edition {
            override val ownerUnlocked: Boolean = false
        }
    }
}
