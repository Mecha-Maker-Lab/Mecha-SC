package com.mmlab.mechasm.core.control.voice

import android.content.Context
import com.mmlab.mechasm.core.control.ControlBus
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.di.IoDispatcher
import com.mmlab.mechasm.core.domain.voice.EnrollResult
import com.mmlab.mechasm.core.domain.voice.Mfcc
import com.mmlab.mechasm.core.domain.voice.SpeechSegmenter
import com.mmlab.mechasm.core.domain.voice.VoiceMatcher
import com.mmlab.mechasm.core.domain.voice.VoiceTrainer
import com.mmlab.mechasm.core.domain.voice.WordMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private typealias Word = List<Array<FloatArray>>

/**
 * كلمات الأوامر بصوت المستخدم: معاملات MFCC فقط (لا الصوت نفسه) في مجلد noBackup،
 * فلا تدخل النسخ الاحتياطي ولا تغادر الهاتف.
 */
@Singleton
class VoiceStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bus: ControlBus,
    private val mic: MicSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) : VoiceTrainer {
    private val file = File(context.noBackupFilesDir, "voice.bin")
    private var words: Map<Command, Word> = load()
    private val counts = MutableStateFlow(count(words))
    override val samples: StateFlow<Map<Command, Int>> = counts.asStateFlow()

    fun matcher(): VoiceMatcher = VoiceMatcher(words)

    override suspend fun record(command: Command): EnrollResult {
        if (!MicSource.granted(context)) return EnrollResult.NO_PERMISSION
        // نوقف الاستماع للأوامر كي لا يتنازعا الميكروفون
        bus.setRecording(true)
        try {
            val segmenter = SpeechSegmenter()
            val audio = withTimeoutOrNull(LISTEN_MS) { mic.frames().mapNotNull(segmenter::onFrame).firstOrNull() } ?: return EnrollResult.NO_SPEECH
            // بعد اكتمال الثلاث يبدأ التسجيل من جديد
            val old = words[command].orEmpty().takeIf { it.size < WordMatcher.MIN_TEMPLATES }.orEmpty()
            val next = old + listOf(Mfcc.of(audio))
            if (next.size == WordMatcher.MIN_TEMPLATES && !WordMatcher.consistent(next)) {
                // نحذف الأبعد عن البقية ويعيد المستخدم مرة واحدة
                val worst = next.indices.maxBy { i -> next.indices.sumOf { j -> if (i == j) 0.0 else WordMatcher.distance(next[i], next[j]).toDouble() } }
                save(words + (command to next.filterIndexed { i, _ -> i != worst }))
                return EnrollResult.INCONSISTENT
            }
            save(words + (command to next))
            return EnrollResult.OK
        } finally {
            bus.setRecording(false)
        }
    }

    override suspend fun forget(command: Command) = save(words - command)

    override suspend fun clear() = save(emptyMap())

    private fun count(w: Map<Command, Word>): Map<Command, Int> = w.mapValues { it.value.size }

    private suspend fun save(next: Map<Command, Word>) = withContext(io) {
        words = next
        counts.value = count(next)
        if (next.isEmpty()) {
            file.delete()
            return@withContext
        }
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(next.size)
            next.forEach { (command, word) ->
                out.writeUTF(command.name)
                out.writeInt(word.size)
                word.forEach { rows ->
                    out.writeInt(rows.size)
                    rows.forEach { row ->
                        out.writeInt(row.size)
                        row.forEach(out::writeFloat)
                    }
                }
            }
        }
    }

    // ملف تالف أو من إصدار آخر ⇒ يسجّل المستخدم من جديد بدل أن يتعطل التطبيق
    private fun load(): Map<Command, Word> = runCatching {
        if (!file.exists()) return emptyMap()
        DataInputStream(file.inputStream().buffered()).use { inp ->
            List(inp.readInt()) {
                Command.valueOf(inp.readUTF()) to List(inp.readInt()) { Array(inp.readInt()) { FloatArray(inp.readInt()) { inp.readFloat() } } }
            }.toMap()
        }
    }.getOrDefault(emptyMap())

    private companion object {
        const val LISTEN_MS = 4_000L
    }
}
