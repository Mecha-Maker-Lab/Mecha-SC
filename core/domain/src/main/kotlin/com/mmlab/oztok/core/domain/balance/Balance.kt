package com.mmlab.oztok.core.domain.balance

import kotlinx.serialization.Serializable

/**
 * نسخة من الرصيد كما يحفظه الخادم (مصدر الحقيقة).
 * الأوقات بالمللي ثانية منذ 1970 كي تُحفظ وتُرسل بسهولة.
 */
@Serializable
data class ServerBalance(
    val planId: String,
    val remaining: Int,
    val unlimited: Boolean,
    val periodStartMillis: Long,
    val nextResetMillis: Long,
    val quota: Int,
    /** معرّفات آخر الخصومات التي طبّقها الخادم، لإزالتها من الطابور المحلي. */
    val recentOps: List<String> = emptyList(),
)

/** خصم محلي لم يُرسل للخادم بعد. المعرّف فريد كي لا يُخصم مرتين. */
@Serializable
data class PendingOp(val id: String, val atMillis: Long)

/** الحالة المحلية: آخر نسخة من الخادم + الخصومات المنتظرة. */
@Serializable
data class LedgerState(
    val server: ServerBalance? = null,
    val pending: List<PendingOp> = emptyList(),
)

/** نتيجة محاولة خصم ضغطة. */
sealed interface DeductResult {
    data class Allowed(val remaining: Int?) : DeductResult
    data object Exhausted : DeductResult
}
