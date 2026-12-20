package com.mmlab.supercontroller.core.domain.repo

/** أنواع الأخطاء التي تعبر بين الطبقات (لا نمرر استثناءات). */
enum class ErrorKind { NO_NETWORK, CANCELLED, NOT_CONFIGURED, NOT_AVAILABLE, SERVER, UNKNOWN }

/** نتيجة عملية: نجاح بقيمة، أو فشل بنوع خطأ معروف. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val kind: ErrorKind) : AppResult<Nothing>
}
