package com.mmlab.supercontroller.core.domain.wake

import kotlinx.coroutines.flow.StateFlow

/** نتيجة تسجيل مرة واحدة من كلمة التنبيه. */
enum class EnrollResult { OK, NO_SPEECH, NO_PERMISSION, INCONSISTENT }

/** تسجيل كلمة التنبيه الشخصية: ثلاث مرات بصوت المستخدم، تبقى على الهاتف ولا تُنسخ احتياطيًا ولا تُزامَن. */
interface WakeWordTrainer {
    /** عدد التسجيلات المحفوظة (0 إلى 3). */
    val samples: StateFlow<Int>

    /** يستمع حتى 4 ثوانٍ لكلمة واحدة ويحفظها. */
    suspend fun record(): EnrollResult

    suspend fun clear()
}
