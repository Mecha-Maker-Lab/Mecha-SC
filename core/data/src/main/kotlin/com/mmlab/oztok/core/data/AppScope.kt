package com.mmlab.oztok.core.data

import javax.inject.Qualifier

/** نطاق Coroutines يعيش بعمر التطبيق (للحفظ والمزامنة في الخلفية). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

/** ساعة قابلة للاستبدال في الاختبارات. */
fun interface Clock {
    fun now(): Long
}
