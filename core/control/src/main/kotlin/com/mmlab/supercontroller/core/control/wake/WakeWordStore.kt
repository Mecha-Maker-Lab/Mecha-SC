package com.mmlab.supercontroller.core.control.wake

import android.content.Context
import com.mmlab.supercontroller.core.control.ControlBus
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.wake.EnrollResult
import com.mmlab.supercontroller.core.domain.wake.Mfcc
import com.mmlab.supercontroller.core.domain.wake.SpeechSegmenter
import com.mmlab.supercontroller.core.domain.wake.WakeWordMatcher
import com.mmlab.supercontroller.core.domain.wake.WakeWordTrainer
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

/**
 * تسجيلات كلمة التنبيه: معاملات MFCC فقط (لا الصوت نفسه) في مجلد noBackup،
 * فلا تدخل النسخ الاحتياطي ولا المزامنة ولا تغادر الهاتف.
 */
@Singleton
class WakeWordStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bus: ControlBus,
    private val mic: MicSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) : WakeWordTrainer {
    private val file = File(context.noBackupFilesDir, "wakeword.bin")
    private var templates: List<Array<FloatArray>> = load()
    private val count = MutableStateFlow(templates.size)
    override val samples: StateFlow<Int> = count.asStateFlow()

    /** المطابق الحالي، أو null إن لم تكتمل التسجيلات. */
    fun matcher(): WakeWordMatcher? = templates.takeIf { it.size >= WakeWordMatcher.MIN_TEMPLATES }?.let(::WakeWordMatcher)

    override suspend fun record(): EnrollResult {
        if (!MicSource.granted(context)) return EnrollResult.NO_PERMISSION
        // نوقف استماع الخدمة كي لا يتنازعا الميكروفون
        bus.setWakeEnrolling(true)
        try {
            val segmenter = SpeechSegmenter()
            val audio = withTimeoutOrNull(LISTEN_MS) { mic.frames().mapNotNull(segmenter::onFrame).firstOrNull() }
                ?: return EnrollResult.NO_SPEECH
            val next = (templates + listOf(Mfcc.of(audio))).takeLast(WakeWordMatcher.MIN_TEMPLATES)
            if (next.size == WakeWordMatcher.MIN_TEMPLATES && !WakeWordMatcher.consistent(next)) {
                // نحذف الأبعد عن البقية ويعيد المستخدم مرة واحدة
                val worst = next.indices.maxBy { i -> next.indices.sumOf { j -> if (i == j) 0.0 else WakeWordMatcher.distance(next[i], next[j]).toDouble() } }
                save(next.filterIndexed { i, _ -> i != worst })
                return EnrollResult.INCONSISTENT
            }
            save(next)
            return EnrollResult.OK
        } finally {
            bus.setWakeEnrolling(false)
        }
    }

    override suspend fun clear() = save(emptyList())

    private suspend fun save(list: List<Array<FloatArray>>) = withContext(io) {
        templates = list
        count.value = list.size
        if (list.isEmpty()) {
            file.delete()
            return@withContext
        }
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(list.size)
            for (t in list) {
                out.writeInt(t.size)
                for (row in t) {
                    out.writeInt(row.size)
                    row.forEach(out::writeFloat)
                }
            }
        }
    }

    private fun load(): List<Array<FloatArray>> = runCatching {
        if (!file.exists()) return emptyList()
        DataInputStream(file.inputStream().buffered()).use { inp ->
            List(inp.readInt()) { Array(inp.readInt()) { FloatArray(inp.readInt()) { inp.readFloat() } } }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val LISTEN_MS = 4_000L
    }
}
