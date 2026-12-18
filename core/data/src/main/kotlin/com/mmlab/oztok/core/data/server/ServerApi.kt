package com.mmlab.oztok.core.data.server

import com.mmlab.oztok.core.domain.balance.PendingOp
import com.mmlab.oztok.core.domain.balance.ServerBalance
import kotlinx.coroutines.flow.Flow

/** رد الخادم على المزامنة: الرصيد الموثوق ومعرّفات الخصومات التي طُبّقت. */
data class SyncResult(val balance: ServerBalance, val acknowledged: List<String>)

/**
 * كل ما يخص الخادم في واجهة واحدة (تنفيذها Firebase). العميل لا يمنح رصيدًا لنفسه أبدًا:
 * الشراء والإعلانات بمكافأة يتحقق منها الخادم.
 */
interface ServerApi {
    /** إنشاء الحساب على الخادم بالخطة المجانية إن لم يكن موجودًا. */
    suspend fun ensureAccount(): ServerBalance

    /** إرسال الخصومات المنتظرة. */
    suspend fun syncUsage(ops: List<PendingOp>): SyncResult

    /** التحقق من شراء Google Play على الخادم. */
    suspend fun verifyPurchase(productId: String, purchaseToken: String): ServerBalance

    /** متابعة الرصيد مباشرة (يتغير بعد الشراء أو مكافأة إعلان). */
    fun observe(uid: String): Flow<ServerBalance?>
}
