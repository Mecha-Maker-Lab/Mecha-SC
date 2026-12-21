package com.mmlab.supercontroller.server

import com.mmlab.supercontroller.core.data.monetization.EntitlementStore
import com.mmlab.supercontroller.core.domain.monetization.ServerApi
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * مزامنة الاستحقاق مع الخادم: نرسل الصرف المحلي أولًا (المطابقة)، ثم نجلب الاستحقاق الموقّع
 * ورخصة رموز جديدة. كل ما يعود يُتحقق من توقيعه قبل حفظه. بلا شبكة: نكمل على الرخصة المحلية.
 */
@Singleton
class EntitlementSync @Inject constructor(private val server: ServerApi, private val store: EntitlementStore) {
    private val lock = Mutex()

    suspend fun sync(): Boolean = lock.withLock {
        if (!server.configured) return@withLock false
        runCatching {
            val pending = store.pending()
            if (pending.isNotEmpty()) store.reconciled(server.reconcile(pending.map { it.runId to it.leaseId }))
            server.entitlement()?.let { store.acceptEntitlement(it) }
            server.lease()?.let { store.acceptLease(it) }
            true
        }.getOrDefault(false)
    }

    /** بعد شراء: الخادم يتحقق من Google Play ويعيد استحقاقًا موقّعًا. */
    suspend fun verify(productId: String, token: String): Boolean = lock.withLock {
        val envelope = runCatching { server.verifyPurchase(productId, token) }.getOrNull() ?: return@withLock false
        store.acceptEntitlement(envelope)
    }
}
