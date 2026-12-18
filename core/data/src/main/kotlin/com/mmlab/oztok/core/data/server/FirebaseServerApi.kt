package com.mmlab.oztok.core.data.server

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.balance.ServerBalance
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** تنفيذ Firebase: Cloud Functions للكتابة، وFirestore للقراءة فقط (القواعد تمنع كتابة العميل). */
@Singleton
class FirebaseServerApi @Inject constructor() : ServerApi {
    private val functions get() = FirebaseFunctions.getInstance()
    private val firestore get() = FirebaseFirestore.getInstance()

    override suspend fun ensureAccount(): ServerBalance = call("ensureAccount", emptyMap<String, Any>()).let { parseBalance(it) }

    override suspend fun syncUsage(ops: List<PendingOp>): SyncResult {
        val data = call("syncUsage", mapOf("ops" to ops.map { mapOf("id" to it.id, "at" to it.atMillis) }))

        @Suppress("UNCHECKED_CAST")
        val acked = (data["acknowledged"] as? List<String>).orEmpty()
        return SyncResult(parseBalance(data), acked)
    }

    override suspend fun verifyPurchase(productId: String, purchaseToken: String): ServerBalance =
        parseBalance(call("verifyPurchase", mapOf("productId" to productId, "purchaseToken" to purchaseToken)))

    override fun observe(uid: String): Flow<ServerBalance?> = callbackFlow {
        val reg = firestore.collection("users").document(uid).addSnapshotListener { snap, _ ->
            trySend(snap?.takeIf { it.exists() }?.let(::fromSnapshot))
        }
        awaitClose { reg.remove() }
    }

    private suspend fun call(name: String, data: Any): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return functions.getHttpsCallable(name).call(data).await().getData() as? Map<String, Any?> ?: emptyMap()
    }

    private fun fromSnapshot(s: DocumentSnapshot): ServerBalance = parseBalance(s.data.orEmpty())

    companion object {
        /** نفس شكل المستند على الخادم (users/{uid}) ورد الدوال. */
        @Suppress("UNCHECKED_CAST")
        fun parseBalance(m: Map<String, Any?>): ServerBalance = ServerBalance(
            planId = m["planId"] as? String ?: "free",
            remaining = (m["remaining"] as? Number)?.toInt() ?: 0,
            unlimited = m["unlimited"] as? Boolean ?: false,
            periodStartMillis = (m["periodStart"] as? Number)?.toLong() ?: 0L,
            nextResetMillis = (m["nextReset"] as? Number)?.toLong() ?: 0L,
            quota = (m["quota"] as? Number)?.toInt() ?: 0,
            recentOps = (m["recentOps"] as? List<String>).orEmpty(),
        )
    }
}
