package com.mmlab.supercontroller.server

import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * عميل خادم Super Controller للاستحقاقات والرموز. النقل والمصادقة في [ServerTransport].
 */
@Singleton
class FirebaseServerApi @Inject constructor(private val transport: ServerTransport) : ServerApi {
    private val json = Json { ignoreUnknownKeys = true }

    override val configured: Boolean get() = transport.configured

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

    private suspend fun post(path: String, body: String): String? = transport.post(path, body)?.takeIf { it.ok }?.body
}
