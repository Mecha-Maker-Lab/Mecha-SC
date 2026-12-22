package com.mmlab.mechasm.core.domain.voice

import com.mmlab.mechasm.core.domain.control.Command
import kotlinx.coroutines.flow.StateFlow

/** نتيجة تسجيل كلمة مرة واحدة. */
enum class EnrollResult { OK, NO_SPEECH, NO_PERMISSION, INCONSISTENT }

/** الأوامر التي يمكن قولها. المستخدم يختار الكلمة بنفسه وبأي لغة، لأننا نقارن بصوته هو. */
val VoiceCommands: List<Command> = listOf(Command.NEXT, Command.LIKE, Command.PREVIOUS, Command.PLAY_PAUSE)

/** تعليم الكلمات: كل كلمة ثلاث مرات بصوت المستخدم، تبقى على الهاتف ولا تُنسخ احتياطيًا. */
interface VoiceTrainer {
    /** عدد التسجيلات المحفوظة لكل أمر (0 إلى 3). */
    val samples: StateFlow<Map<Command, Int>>

    /** يستمع حتى 4 ثوانٍ لكلمة واحدة ويحفظها. */
    suspend fun record(command: Command): EnrollResult

    /** ينسى كلمة أمر واحد. */
    suspend fun forget(command: Command)
    suspend fun clear()
}
