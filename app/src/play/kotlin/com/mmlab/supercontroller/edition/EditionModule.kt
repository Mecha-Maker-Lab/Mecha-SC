package com.mmlab.supercontroller.edition

import com.mmlab.supercontroller.core.domain.edition.Edition
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** نسخة المتجر: لا شيء مفتوح محليًا؛ الاستحقاقات تأتي موقّعة من الخادم فقط. */
@Module
@InstallIn(SingletonComponent::class)
object EditionModule {
    @Provides
    fun edition(): Edition = object : Edition {
        override val ownerUnlocked: Boolean = false
    }
}
