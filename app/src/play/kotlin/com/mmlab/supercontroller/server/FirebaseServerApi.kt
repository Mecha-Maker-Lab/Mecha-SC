package com.mmlab.supercontroller.server

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.mmlab.supercontroller.BuildConfig
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.monetization.EntitlementRepository
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * عميل خادم Super Controller (Firebase Functions تحت /v1). كل طلب يحمل رمز Firebase Auth المجهول
 * ورمز App Check (Play Integrity). لا مفاتيح سرية في التطبيق، ولا نثبّت شهادات Google (حسب التوصية).
 */
@Singleton
class FirebaseServerApi @Inject constructor(
    @ApplicationContext private val context: Context,
    private val entitlements: EntitlementRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ServerApi {
    private val json = Json { ignoreUnknownKeys = true }

    override val configured: Boolean
        get() = BuildConfig.SERVER_URL.startsWith("https://") && FirebaseApp.getApps(context).isNotEmpty()

    private var appCheckReady = false

    override suspend fun verifyPurchase(productId: String, purchaseToken: String): String? = post(
        "purchases/verify",
        buildJsonObject {
            put("productId", productId)
            put("purchaseToken", purchaseToken)
        }.toString(),
    )?.let(::envelope)

    override suspend fun entitlement(): String? = post("entitlement", "{}")?.let(::envelope)

    override suspend fun lease(): String? = post("lease", "{}")?.let(::envelope)

    override suspend fun reconcile(runIds: List<Pair<String, String>>): Set<String> {
        val body = buildJsonObject {
            put(
                "spends",
                buildJsonArray {
                    runIds.forEach { (run, lease) ->
                        add(
                            buildJsonObject {
                                put("runId", run)
                                put("leaseId", lease)
                            },
                        )
                    }
                },
            )
        }.toString()
        val res = post("lease/reconcile", body) ?: return emptySet()
        return runCatching {
            (json.parseToJsonElement(res).jsonObject["accepted"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet()
        }.getOrNull() ?: emptySet()
    }

    /** الاستجابة: {"envelope": {...}} ⇒ نعيد الغلاف نصًا ليُتحقق من توقيعه محليًا. */
    private fun envelope(res: String): String? = runCatching { json.parseToJsonElement(res).jsonObject["envelope"]?.toString() }.getOrNull()

    private suspend fun post(path: String, body: String): String? {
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
                if (c.responseCode in OK) c.inputStream.bufferedReader().use { it.readText() } else null
            } finally {
                c.disconnect()
            }
        }
    }

    private companion object {
        const val TIMEOUT = 15_000
        val OK = 200..299
    }
}
