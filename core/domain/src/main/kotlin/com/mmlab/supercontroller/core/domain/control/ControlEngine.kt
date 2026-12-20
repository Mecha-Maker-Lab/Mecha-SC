package com.mmlab.supercontroller.core.domain.control

import com.mmlab.supercontroller.core.domain.ads.AdBreakSchedule
import com.mmlab.supercontroller.core.domain.ads.ScrollResult
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import javax.inject.Inject

/** ما يجب فعله بعد ضغطة زر. */
sealed interface Decision {
    /** لا شيء: زر غير معروف، أو Super Controller متوقف، أو TikTok ليس في المقدمة. */
    data object Ignore : Decision

    /** تنفيذ الإيماءة. [untilBreak] لتحديث شاشة السيارة (null = لا عدّ: تشغيل/إيقاف أو الجلسة الأولى). */
    data class Perform(val action: ControlAction, val untilBreak: Int?, val counted: Boolean) : Decision

    /** حان وقت الإعلان: لا تمرير، وتُفتح شاشة الاستراحة الإعلانية. */
    data object AdBreak : Decision
}

/** حالة الاستقبال: مصدر الحالة لكل ضغطة. */
fun interface ForegroundCheck {
    /** هل التطبيق الظاهر الآن TikTok مدعوم؟ يُستدعى قبل كل إجراء. */
    fun isTikTokInForeground(): Boolean
}

/**
 * قلب Super Controller: يحوّل الزر إلى قرار. يُستدعى لكل ضغطة (لا تأخير ولا منع للضغطات السريعة).
 */
class ControlEngine @Inject constructor(private val settings: SettingsRepository, private val adBreaks: AdBreakRepository) {
    suspend fun onKey(keyCode: Int, foreground: ForegroundCheck): Decision {
        val s = settings.current()
        val action = KeyMapper.map(keyCode, s.reversed)?.takeIf { s.enabled }
        // فحص التطبيق الظاهر قبل كل إجراء: لا عدّ ولا إيماءة خارج TikTok
        if (action == null || !foreground.isTikTokInForeground()) return Decision.Ignore
        // التشغيل/الإيقاف لا يُحتسب، ولا إعلانات في الجلسة الأولى الكاملة
        if (!action.isScroll || !AdBreakSchedule.adsAllowed(s.sessionCount)) return Decision.Perform(action, untilBreak = null, counted = false)
        return when (val r = adBreaks.onScroll()) {
            is ScrollResult.Allowed -> Decision.Perform(action, r.untilBreak, counted = true)
            ScrollResult.BreakDue -> Decision.AdBreak
        }
    }
}
