package com.mmlab.supercontroller.edition

import com.mmlab.supercontroller.core.domain.edition.Edition
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** نسخة المالك: كل الميزات مفتوحة، بلا إعلانات ولا شراء. هذا الملف لا يُبنى في نسخة المتجر. */
@Module
@InstallIn(SingletonComponent::class)
object EditionModule {
    @Provides
    fun edition(): Edition = OwnerUnlock
}

/** فتح المالك: موجود في مصدر owner وحده، ويتحقق اختبار من غيابه عن APK المتجر. */
object OwnerUnlock : Edition {
    override val ownerUnlocked: Boolean = true
}
