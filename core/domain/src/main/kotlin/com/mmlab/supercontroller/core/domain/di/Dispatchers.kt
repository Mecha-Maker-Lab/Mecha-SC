package com.mmlab.supercontroller.core.domain.di

import javax.inject.Qualifier

/** مُرسِلات Coroutines تُحقن دائمًا (لا نكتب Dispatchers.IO مباشرة) كي تُستبدل في الاختبارات. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
