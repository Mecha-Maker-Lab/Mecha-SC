package com.mmlab.mechasm.core.domain.control

import com.mmlab.mechasm.core.domain.ads.SpendResult
import com.mmlab.mechasm.core.domain.edition.Edition
import com.mmlab.mechasm.core.domain.repo.BalanceRepository
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import javax.inject.Inject

/** ما يجب فعله بعد مُدخل تحكم. */
sealed interface Decision {
    /** لا شيء: زر غير مربوط، أو التحكم متوقف، أو التطبيق الظاهر غير مدعوم لهذا الأمر. */
    data object Ignore : Decision
    data class Perform(val command: Command, val gesture: Gesture) : Decision

    /** انتهى الرصيد: لا تنفيذ، وتُفتح شاشة الاستراحة داخل Mecha SM. */
    data object AdBreak : Decision
}

/** التطبيق الظاهر الآن، يُسأل قبل كل إجراء (من خدمة Accessibility). */
fun interface ForegroundApp {
    fun packageName(): String?
}

/** مصدر الربط الحالي. */
fun interface BindingSource {
    suspend fun bindings(): Map<BindingKey, Command>
}

/**
 * قلب التحكم: يحوّل أي مُدخل (زر، صوت، تمرير تلقائي) إلى قرار.
 * كل أمر منفَّذ يخصم واحدًا من الرصيد، أيًا كانت الطريقة.
 */
class ControlEngine @Inject constructor(
    private val settings: SettingsRepository,
    private val balance: BalanceRepository,
    private val edition: Edition,
    private val bindings: BindingSource,
) {
    /** ضغطة زر. */
    suspend fun onInput(input: ControlInput, foreground: ForegroundApp): Decision {
        val command = bindings.bindings()[BindingKey(input.method, input.key, input.press)] ?: return Decision.Ignore
        return onCommand(command, foreground)
    }

    /** أمر مباشر (من الصوت أو التمرير التلقائي): نفس قواعد الرصيد والتطبيق الظاهر. */
    suspend fun onCommand(command: Command, foreground: ForegroundApp): Decision {
        if (!settings.current().enabled) return Decision.Ignore
        val gesture = SupportedApps.gestureFor(foreground.packageName(), command) ?: return Decision.Ignore
        if (edition.ownerUnlocked) return Decision.Perform(command, gesture)
        return if (balance.spend() == SpendResult.OK) Decision.Perform(command, gesture) else Decision.AdBreak
    }
}
