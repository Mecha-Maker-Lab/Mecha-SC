package com.mmlab.supercontroller.core.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mmlab.supercontroller.core.devices.LocalNetwork
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.automation.RunReport
import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** قنوات الإشعارات وإشعارات التشغيل. لا نعرض أي بيانات اعتماد في الإشعار. */
@Singleton
class RunNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val ids = AtomicInteger(FIRST_ID)

    fun ensureChannels() {
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, context.getString(R.string.au_ch_service), NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_RUNS, context.getString(R.string.au_ch_runs), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_USER, context.getString(R.string.au_ch_user), NotificationManager.IMPORTANCE_HIGH))
    }

    private fun allowed(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        nm.areNotificationsEnabled()

    /** إشعار «الأتمتة تعمل» لخدمة المقدمة. */
    fun serviceNotification(count: Int) = NotificationCompat.Builder(context, CH_SERVICE)
        .setSmallIcon(R.drawable.au_ic_bolt)
        .setContentTitle(context.getString(R.string.au_running))
        .setContentText(context.resources.getQuantityString(R.plurals.au_running_count, count).replace("%d", count.toString()))
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(launchApp())
        .build()

    fun custom(title: String, text: String): Boolean = post(CH_USER, title, text, launchApp())

    fun tapToOpen(intent: Intent, label: String): Boolean {
        val pi = PendingIntent.getActivity(context, ids.get(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return post(CH_USER, context.getString(R.string.au_tap_to_open), label, pi)
    }

    /** إشعار بعد التشغيل: الفشل دائمًا، والنجاح فقط إن طلبه المستخدم، والتخطي لنفاد الرموز. */
    fun report(r: RunReport) {
        val text = when {
            r.tokensEmpty -> context.getString(R.string.au_no_tokens)
            r.record.outcome == RunOutcome.FAILED -> context.getString(R.string.au_failed, reason(r.record.reason))
            r.record.outcome == RunOutcome.SUCCESS && r.automation.notifyOnRun -> context.getString(R.string.au_done)
            else -> return
        }
        post(CH_RUNS, r.automation.name, text, launchApp())
    }

    private fun reason(r: RunReason): String = context.getString(
        when (r) {
            RunReason.PERMISSION_MISSING -> R.string.au_r_permission
            RunReason.DEVICE_UNREACHABLE -> R.string.au_r_device
            RunReason.NETWORK -> R.string.au_r_network
            RunReason.URL_NOT_ALLOWED -> R.string.au_r_url
            RunReason.ACCOUNT_RELINK -> R.string.au_r_relink
            RunReason.SHIZUKU_REQUIRED -> R.string.au_r_shizuku
            RunReason.BACKGROUND_START_BLOCKED -> R.string.au_r_background
            else -> R.string.au_r_unknown
        },
    )

    private fun post(channel: String, title: String, text: String, pi: PendingIntent?): Boolean {
        if (!allowed()) return false
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.au_ic_bolt)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(ids.incrementAndGet(), n)
        return true
    }

    private fun launchApp(): PendingIntent? = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val CH_SERVICE = "automation_service"
        const val CH_RUNS = "automation_runs"
        const val CH_USER = "automation_user"
        const val SERVICE_ID = 4100
        private const val FIRST_ID = 4200
    }
}

/** نطق نص بمحرك TTS على الجهاز (بلغة التطبيق). */
@Singleton
class Speaker @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun speak(text: String): Boolean = withContext(kotlinx.coroutines.Dispatchers.Main) {
        withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                var tts: TextToSpeech? = null
                tts = TextToSpeech(context) { status ->
                    val engine = tts
                    if (status != TextToSpeech.SUCCESS || engine == null) {
                        cont.resume(false)
                        return@TextToSpeech
                    }
                    engine.language = Locale.getDefault()
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            engine.shutdown()
                            if (cont.isActive) cont.resume(true)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            engine.shutdown()
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    engine.speak(text.take(MAX_CHARS), TextToSpeech.QUEUE_ADD, null, "sc")
                }
                cont.invokeOnCancellation { tts?.shutdown() }
            }
        } ?: false
    }

    private companion object {
        const val TIMEOUT_MS = 30_000L
        const val MAX_CHARS = 500
    }
}

/**
 * Webhook: HTTPS للإنترنت، وHTTP على الشبكة المحلية فقط. نتحقق من العنوان قبل الإرسال
 * ومن العنوان الفعلي بعد حل الاسم (منع إعادة الربط DNS إلى الإنترنت عبر HTTP). لا تتبع لإعادة التوجيه.
 */
@Singleton
class WebhookClient(@IoDispatcher private val io: CoroutineDispatcher, private val lanAllowed: () -> Boolean) {
    @Inject constructor(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher) : this(io, { LocalNetwork.granted(context) })

    suspend fun send(a: Action.Webhook): ActionResult = withContext(io) {
        if (UrlPolicy.check(a.url) !is UrlPolicy.Result.Allowed) return@withContext ActionResult.Failed(RunReason.URL_NOT_ALLOWED)
        val url = URL(a.url.trim())
        if (url.protocol.equals("http", true)) {
            val resolved = runCatching { InetAddress.getAllByName(url.host) }.getOrNull()
                ?: return@withContext ActionResult.Failed(RunReason.NETWORK)
            if (!resolved.all { UrlPolicy.isLocalAddress(it.address) }) return@withContext ActionResult.Failed(RunReason.URL_NOT_ALLOWED)
            // Android 17+: الشبكة المحلية تحتاج إذن ACCESS_LOCAL_NETWORK
            if (!lanAllowed()) return@withContext ActionResult.Failed(RunReason.PERMISSION_MISSING)
        }
        runCatching {
            val c = url.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = TIMEOUT
                c.readTimeout = TIMEOUT
                c.requestMethod = a.method.name
                c.setRequestProperty("User-Agent", "SuperController")
                a.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (a.body.isNotEmpty() && a.method != HttpMethod.GET) {
                    c.doOutput = true
                    c.outputStream.use { it.write(a.body.toByteArray()) }
                }
                c.responseCode
            } finally {
                c.disconnect()
            }
        }.fold(
            onSuccess = { if (it in OK) ActionResult.Done else ActionResult.Failed(RunReason.NETWORK) },
            onFailure = { ActionResult.Failed(RunReason.NETWORK) },
        )
    }

    private companion object {
        const val TIMEOUT = 10_000
        val OK = 200..299
    }
}
