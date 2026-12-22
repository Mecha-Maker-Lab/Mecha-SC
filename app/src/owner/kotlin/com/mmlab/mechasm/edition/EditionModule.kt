package com.mmlab.mechasm.edition

import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.RewardOutcome
import com.mmlab.mechasm.core.domain.repo.RewardedAds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** نسخة المالك: أوامر بلا حد وبلا إعلانات. هذا الملف لا يُبنى في نسخة المتجر. */
@Module
@InstallIn(SingletonComponent::class)
object EditionModule {
    @Provides
    fun edition(): Edition = OwnerUnlock

    @Provides
    fun rewarded(): RewardedAds = RewardedAds { RewardOutcome.UNAVAILABLE }
}

/** فتح المالك: موجود في مصدر owner وحده، ويتحقق فحص من غيابه عن APK المتجر. */
object OwnerUnlock : Edition {
    override val ownerUnlocked: Boolean = true
}
