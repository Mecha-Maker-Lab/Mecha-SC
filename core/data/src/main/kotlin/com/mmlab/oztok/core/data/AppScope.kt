package com.mmlab.oztok.core.data

import javax.inject.Qualifier

/** نطاق Coroutines يعيش بعمر التطبيق (للحفظ في الخلفية). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope
