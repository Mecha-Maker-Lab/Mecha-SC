package com.mmlab.supercontroller.core.domain.control

import com.mmlab.supercontroller.core.domain.ads.CommandResult
import com.mmlab.supercontroller.core.domain.monetization.AdsPolicy
import com.mmlab.supercontroller.core.domain.repo.AdBreakRepository
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import javax.inject.Inject

/** ما يجب فعله بعد مُدخل تحكم. */
sealed interface Decision {
    /** لا شيء: مفتاح غير مربوط، أو التحكم متوقف، أو التطبيق الظاهر غير مدعوم لهذا الأمر. */
    data object Ignore : Decision

    /** تنفيذ الإيماءة. [untilBreak] للمؤشر على الشاشة (null = لا عدّ: إعلانات غير فعّالة). */
    data class Perform(val command: Command, val gesture: Gesture, val untilBreak: Int?) : Decision

    /** حان وقت الإعلان: لا تنفيذ، وتُفتح شاشة الاستراحة داخل Super Controller. */
    data object AdBreak : Decision

    /** إجراء إضافي مربوط (فتح تطبيق، ميكا، رجوع، رسالة سريعة، أتمتة). لا يُحتسب للإعلان. */
    data class Assigned(val assignment: Assignment) : Decision
}

/** التطبيق الظاهر الآن، يُسأل قبل كل إجراء (من خدمة Accessibility). */
fun interface ForegroundApp {
    fun packageName(): String?
}

/** مصدر الربط الحالي (ملف الجهاز المختار، أو الافتراضي). */
fun interface BindingSource {
    suspend fun bindings(): Map<BindingKey, Assignment>
}

/**
 * قلب التحكم: يحوّل أي مُدخل (زر، صوت، حركة، كاميرا، تمرير تلقائي) إلى قرار.
 * كل أمر تحكم منفَّذ يُحتسب نحو الاستراحة الإعلانية عبر كل الطرق معًا.
 */
class ControlEngine @Inject constructor(
    private val settings: SettingsRepository,
    private val adBreaks: AdBreakRepository,
    private val ads: AdsPolicy,
    private val bindings: BindingSource,
) {
    /** مُدخل خام من طريقة تحكم. */
    suspend fun onInput(input: ControlInput, foreground: ForegroundApp): Decision {
        if (!settings.current().enabled) return Decision.Ignore
        val assignment = bindings.bindings()[BindingKey(input.method, input.key, input.press)] ?: return Decision.Ignore
        return when (assignment) {
            is Assignment.Control -> onCommand(assignment.command, foreground)
            else -> Decision.Assigned(assignment)
        }
    }

    /** أمر مباشر (من ميكا أو التمرير التلقائي): نفس قواعد العدّ والتطبيق الظاهر. */
    suspend fun onCommand(command: Command, foreground: ForegroundApp): Decision {
        if (!settings.current().enabled) return Decision.Ignore
        val gesture = SupportedApps.gestureFor(foreground.packageName(), command) ?: return Decision.Ignore
        if (!ads.adsActive()) return Decision.Perform(command, gesture, untilBreak = null)
        return when (val r = adBreaks.onCommand()) {
            is CommandResult.Allowed -> Decision.Perform(command, gesture, r.untilBreak)
            CommandResult.BreakDue -> Decision.AdBreak
        }
    }
}
