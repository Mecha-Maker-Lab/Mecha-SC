package com.mmlab.supercontroller.core.automation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.voice.VoicePicker
import com.mmlab.supercontroller.core.domain.voice.WavVoice
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** نتيجة النطق: يفرّق بين غياب المحرك وغياب لغة المستخدم كي نخبره بما ينقص بدل الصمت. */
enum class SpeakResult { DONE, INTERRUPTED, NO_ENGINE, NO_LANGUAGE, FAILED }

/**
 * صوت ميكا. الأولوية لجملة مسجّلة بصوت معلّق (assets/voice/<لغة>/<مفتاح>.ogg)، وإلا فصوت الهاتف:
 * نولّد الجملة في ملف، ونعالجها بلمسة آلية خفيفة، ونشغّلها مع مستوى الصوت لحظيًا ([level]) لإضاءة الفم.
 */
@Singleton
class Speaker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val lock = Mutex()
    private var engine: TextToSpeech? = null
    private var playing: Job? = null
    private val _level = MutableStateFlow(0f)

    /** شدة صوت ميكا الآن (0 صامت، 1 أقصى). */
    val level: StateFlow<Float> = _level.asStateFlow()

    /** ينطق [text]؛ [key] مفتاح الجملة المسجّلة إن وُجدت. نطق جديد يقطع السابق. */
    suspend fun speak(text: String, key: String? = null): SpeakResult {
        stop()
        return lock.withLock {
            // مهمة منفصلة: الإسكات يلغيها وحدها ولا يلغي من طلب النطق
            supervisorScope {
                val job = async { line(text, key) }
                playing = job
                try {
                    job.await()
                } catch (_: CancellationException) {
                    ensureActive()
                    SpeakResult.INTERRUPTED
                } finally {
                    _level.value = 0f
                    playing = null
                }
            }
        }
    }

    private suspend fun line(text: String, key: String?): SpeakResult {
        val recorded = key?.let(::recording) ?: return synthesize(text)
        return recorded.use { r -> play({ it.setDataSource(r.fileDescriptor, r.startOffset, r.length) }, null) }
    }

    /** يسكت فورًا (لمسة المستخدم أو بدء الاستماع). */
    fun stop() {
        playing?.cancel()
    }

    /** الهاتف صامت أو على الاهتزاز: ميكا يكتفي بالنص. */
    fun ringerSilent(): Boolean = context.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL

    /** أصوات الهاتف المتاحة للغة التطبيق، المرجّح أنها رجالية أولًا. */
    suspend fun voices(): List<String> = VoicePicker.sort(offered(ready() ?: return emptyList()).map { it.name })

    /** بعض الأجهزة ما زالت تسمّي الإندونيسية in؛ مجلد التسجيلات id دائمًا. */
    private fun recording(key: String) = runCatching {
        val lang = Locale.getDefault().language.let { if (it == "in") "id" else it }
        context.assets.openFd("voice/$lang/$key.ogg")
    }.getOrNull()

    private suspend fun synthesize(text: String): SpeakResult {
        val tts = ready() ?: return SpeakResult.NO_ENGINE
        if (!prepare(tts)) return SpeakResult.NO_LANGUAGE
        val file = File(context.cacheDir, FILE)
        return try {
            if (!render(tts, text.take(MAX_CHARS), file)) return SpeakResult.FAILED
            // اللمسة الآلية على العيّنات نفسها؛ صيغة غير متوقعة تُشغّل كما هي
            val envelope = withContext(io) { WavVoice.process(file.readBytes())?.also { file.writeBytes(it.wav) }?.envelope }
            play({ it.setDataSource(file.path) }, envelope)
        } catch (_: java.io.IOException) {
            // المحرّك قال «تم» ولم يكتب الملف
            SpeakResult.FAILED
        } finally {
            withContext(NonCancellable + io) { file.delete() }
        }
    }

    private suspend fun ready(): TextToSpeech? = engine ?: withContext(Dispatchers.Main) {
        withTimeoutOrNull(INIT_MS) {
            suspendCancellableCoroutine { cont ->
                var tts: TextToSpeech? = null
                tts = TextToSpeech(context) { status -> if (cont.isActive) cont.resume(tts.takeIf { status == TextToSpeech.SUCCESS }) }
            }
        }?.also { engine = it }
    }

    /** اللغة ثم الصوت: اختيار المستخدم، وإلا أفضل صوت رجالي، وإلا الافتراضي بطبقة أعمق. */
    private suspend fun prepare(tts: TextToSpeech): Boolean {
        val ok = tts.setLanguage(Locale.getDefault()) >= TextToSpeech.LANG_AVAILABLE
        if (!ok) return false
        val offered = offered(tts)
        val names = offered.map { it.name }
        val chosen = settings.current().mikaVoice?.takeIf { it in names } ?: VoicePicker.male(names)
        offered.firstOrNull { it.name == chosen }?.let { tts.voice = it }
        tts.setPitch(if (chosen != null && VoicePicker.isMale(chosen)) PITCH_MALE else PITCH_DEEPER)
        tts.setSpeechRate(RATE)
        return true
    }

    private fun offered(tts: TextToSpeech): List<Voice> = runCatching {
        tts.voices.filter { it.locale.language == Locale.getDefault().language && !it.isNetworkConnectionRequired && NOT_INSTALLED !in it.features.orEmpty() }
    }.getOrNull().orEmpty()

    private suspend fun render(tts: TextToSpeech, text: String, file: File): Boolean = withTimeoutOrNull(RENDER_MS) {
        suspendCancellableCoroutine { cont ->
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (cont.isActive) cont.resume(false)
                }
            })
            if (tts.synthesizeToFile(text, null, file, UTTERANCE) != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
            cont.invokeOnCancellation { tts.stop() }
        }
    } ?: false

    /** يشغّل الصوت ويحدّث [level] من الغلاف المحسوب، أو بنبض تقريبي للجمل المسجّلة. */
    private suspend fun play(source: (MediaPlayer) -> Unit, envelope: FloatArray?): SpeakResult {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            withContext(io) {
                source(player)
                player.prepare()
            }
            coroutineScope {
                val meter = launchMeter(this, player, envelope)
                suspendCancellableCoroutine { cont ->
                    player.setOnCompletionListener { if (cont.isActive) cont.resume(SpeakResult.DONE) }
                    player.setOnErrorListener { _, _, _ ->
                        if (cont.isActive) cont.resume(SpeakResult.FAILED)
                        true
                    }
                    player.start()
                }.also { meter.cancel() }
            }
        } catch (_: java.io.IOException) {
            SpeakResult.FAILED
        } finally {
            player.release()
        }
    }

    private fun launchMeter(scope: CoroutineScope, player: MediaPlayer, envelope: FloatArray?): Job = scope.launch {
        while (true) {
            delay(WavVoice.FRAME_MS.toLong())
            val at = runCatching { player.currentPosition }.getOrDefault(0) / WavVoice.FRAME_MS
            _level.value = envelope?.getOrNull(at) ?: if (envelope == null) WavVoice.syllable(at) else 0f
        }
    }

    private companion object {
        const val FILE = "mika_line.wav"
        const val UTTERANCE = "mika"
        const val NOT_INSTALLED = "notInstalled"
        const val INIT_MS = 8_000L
        const val RENDER_MS = 30_000L
        const val MAX_CHARS = 500
        const val PITCH_MALE = 0.92f
        const val PITCH_DEEPER = 0.74f
        const val RATE = 0.98f
    }
}
