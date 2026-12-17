package com.mmlab.oztok.core.domain.control

import com.mmlab.oztok.core.domain.balance.DeductResult
import com.mmlab.oztok.core.domain.repo.BalanceRepository
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import javax.inject.Inject

/** ما يجب فعله بعد ضغطة زر. */
sealed interface Decision {
    /** لا شيء: زر غير معروف، أو OzTok متوقف، أو TikTok ليس في المقدمة. */
    data object Ignore : Decision

    /** تنفيذ الإيماءة. [remaining] لتحديث شاشة السيارة (null = بلا حد أو مجاني). */
    data class Perform(val action: ControlAction, val remaining: Int?, val counted: Boolean) : Decision

    /** نفد الرصيد: لا تمرير، وتُفتح شاشة الإعلان بمكافأة. */
    data object Exhausted : Decision
}

/** حالة الاستقبال: مصدر الحالة لكل ضغطة. */
fun interface ForegroundCheck {
    /** هل التطبيق الظاهر الآن TikTok مدعوم؟ يُستدعى قبل كل إجراء. */
    fun isTikTokInForeground(): Boolean
}

/**
 * قلب OzTok: يحوّل الزر إلى قرار. يُستدعى لكل ضغطة (لا تأخير ولا منع للضغطات السريعة).
 */
class ControlEngine @Inject constructor(private val settings: SettingsRepository, private val balance: BalanceRepository) {
    suspend fun onKey(keyCode: Int, foreground: ForegroundCheck): Decision {
        val s = settings.current()
        val action = KeyMapper.map(keyCode, s.reversed)?.takeIf { s.enabled }
        // فحص التطبيق الظاهر قبل كل إجراء: لا خصم ولا إيماءة خارج TikTok
        if (action == null || !foreground.isTikTokInForeground()) return Decision.Ignore
        if (!action.consumesBalance) return Decision.Perform(action, remaining = null, counted = false)
        return when (val r = balance.deduct()) {
            is DeductResult.Allowed -> Decision.Perform(action, r.remaining, counted = true)
            DeductResult.Exhausted -> Decision.Exhausted
        }
    }
}
