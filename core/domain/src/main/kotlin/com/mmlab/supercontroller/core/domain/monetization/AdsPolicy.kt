package com.mmlab.supercontroller.core.domain.monetization

/**
 * هل الإعلانات فعّالة الآن؟ false في: نسخة المالك، اشتراك فعّال موقَّع من الخادم، ساعة بلا إعلانات،
 * شاشة Android TV، والجلسة الأولى. التنفيذ في طبقة البيانات؛ المجال يسأل فقط.
 */
fun interface AdsPolicy {
    suspend fun adsActive(): Boolean
}

/** قاعدة الإعلانات (منطق خالص) يستدعيها تنفيذ [AdsPolicy]. */
object AdsRules {
    fun active(sessionCount: Int, isTv: Boolean, ownerUnlocked: Boolean, adsRemoved: Boolean): Boolean =
        !ownerUnlocked && !isTv && !adsRemoved && com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule.adsAllowed(sessionCount)
}
