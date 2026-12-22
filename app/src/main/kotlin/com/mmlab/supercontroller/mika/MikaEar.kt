package com.mmlab.supercontroller.mika

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mmlab.supercontroller.core.domain.voice.SpeechLocale
import java.util.Locale

/** لماذا لم يسمع ميكا: كل سبب له رسالة تقول للمستخدم ما يفعله. */
enum class HearFailure { NOT_HEARD, NO_INTERNET, NO_SERVICE, NO_PERMISSION }

/**
 * أذن ميكا: التعرّف على الجهاز أولًا (Android 12+)، فإن لم تتوفر لغة المستخدم عليه ينتقل فورًا
 * إلى خدمة الكلام في الهاتف (تحتاج إنترنت غالبًا)، ويخبر المستخدم بذلك مرة. تُستخدم على الخيط الرئيسي فقط.
 */
internal class MikaEar(private val context: Context, private val sink: HearSink, private val onStart: () -> Unit) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    private var onDevice = false

    /** اللغة غير متاحة على الجهاز: لا نعيد المحاولة هناك في هذه الجلسة. */
    private var deviceUnavailable = false

    fun listen() {
        sink.quiet()
        if (recognizer == null) recognizer = create() ?: return sink.failedToHear(HearFailure.NO_SERVICE)
        sink.listening(true)
        recognizer?.startListening(intent())
    }

    fun stop() {
        recognizer?.cancel()
        sink.listening(false)
    }

    private fun intent(): Intent {
        val locales = context.resources.configuration.locales
        val system = android.content.res.Resources.getSystem().configuration.locales
        val tags = (0 until system.size()).map { system[it].toLanguageTag() } + (0 until locales.size()).map { locales[it].toLanguageTag() }
        val tag = SpeechLocale.tag(Locale.getDefault().toLanguageTag(), tags)
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
    }

    private fun create(): SpeechRecognizer? {
        val local = !deviceUnavailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        onDevice = local
        val r = when {
            local && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            else -> null
        }
        r?.setRecognitionListener(this)
        return r
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    override fun onResults(results: Bundle?) {
        sink.listening(false)
        val text = results.best()
        if (text.isNullOrBlank()) sink.failedToHear(HearFailure.NOT_HEARD) else sink.onText(text)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        partialResults.best()?.let(sink::hearing)
    }

    private fun Bundle?.best(): String? = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    override fun onError(error: Int) {
        val quietRoom = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        val denied = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
        val localBroken = onDevice && !quietRoom && !denied
        if (localBroken && SpeechRecognizer.isRecognitionAvailable(context)) {
            // اللغة غير منزّلة أو الخدمة المحلية تعطلت: نكمل بخدمة الهاتف دون أن يعيد المستخدم الضغط
            deviceUnavailable = true
            release()
            sink.onlineNotice()
            listen()
            return
        }
        release()
        sink.listening(false)
        sink.failedToHear(
            when {
                denied -> HearFailure.NO_PERMISSION
                quietRoom || error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> HearFailure.NOT_HEARD
                error in NETWORK_ERRORS -> HearFailure.NO_INTERNET
                else -> HearFailure.NO_SERVICE
            },
        )
    }

    override fun onReadyForSpeech(params: Bundle?) = onStart()

    // الشدة بين ‎-2 و10 ديسيبل تقريبًا في معظم المحركات
    override fun onRmsChanged(rmsdB: Float) = sink.voiceLevel(((rmsdB + RMS_FLOOR) / RMS_RANGE).coerceIn(0f, 1f))

    override fun onBeginningOfSpeech() = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    private companion object {
        const val RMS_FLOOR = 2f
        const val RMS_RANGE = 12f
        val NETWORK_ERRORS = setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER)
    }
}
