package com.mmlab.supercontroller.server

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** رد الخادم: رمز HTTP والجسم (نص JSON). */
data class ServerReply(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
}

/**
 * النقل المشترك إلى خادم Super Controller (Firebase Functions تحت /v1). كل طلب يحمل رمز Firebase Auth
 * ورمز App Check (Play Integrity) ومعرّف التثبيت. لا مفاتيح سرية في التطبيق، ولا نثبّت شهادات Google.
 */
@Singleton
class ServerTransport @Inject constructor(
    @ApplicationContext private val context: Context,
    private val entitlements: EntitlementRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    val configured: Boolean
        get() = BuildConfig.SERVER_URL.startsWith("https://") && FirebaseApp.getApps(context).isNotEmpty()

    private var appCheckReady = false

    /** يرسل POST إلى /v1/[path]؛ null إن لم يكن الخادم مُعدًّا أو تعذّر الحصول على الرموز. */
    suspend fun post(path: String, body: String): ServerReply? {
        if (!configured) return null
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser ?: auth.signInAnonymously().await().user ?: return null
        val idToken = user.getIdToken(false).await().token ?: return null
        if (!appCheckReady) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
            appCheckReady = true
        }
        val appCheck = runCatching { FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token }.getOrNull() ?: return null
        val install = entitlements.installId()
        return withContext(io) {
            val c = URL("${BuildConfig.SERVER_URL.trimEnd('/')}/v1/$path").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = TIMEOUT
                c.readTimeout = TIMEOUT
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Authorization", "Bearer $idToken")
                c.setRequestProperty("X-Firebase-AppCheck", appCheck)
                c.setRequestProperty("X-Install-Id", install)
                c.outputStream.use { it.write(body.toByteArray()) }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                ServerReply(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                c.disconnect()
            }
        }
    }

    private companion object {
        const val TIMEOUT = 15_000
    }
}
