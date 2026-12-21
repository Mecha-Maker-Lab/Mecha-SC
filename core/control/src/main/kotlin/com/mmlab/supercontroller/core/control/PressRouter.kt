package com.mmlab.supercontroller.core.control

import android.os.SystemClock
import com.mmlab.supercontroller.core.domain.control.BindingSource
import com.mmlab.supercontroller.core.domain.control.ControlInput
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.control.PressDetector
import com.mmlab.supercontroller.core.domain.control.PressType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * يحوّل نزول/رفع الأزرار إلى ضغطات مصنّفة (مفرد، مزدوج، ثلاثي، طويل) لكل زر على حدة.
 * إن لم يكن للزر ربط متعدد يُرسل المفرد فور الرفع، فلا تأخير على المستخدم العادي.
 */
@Singleton
class PressRouter @Inject constructor(
    private val bindings: BindingSource,
    @ControlScope private val scope: CoroutineScope,
) {
    private data class Slot(val detector: PressDetector, var ticker: Job? = null)

    private val slots = HashMap<Pair<ControlMethod, String>, Slot>()

    /** نزول الزر. [onPress] يُستدعى على الخيط الرئيسي لكل ضغطة مكتملة. */
    fun down(method: ControlMethod, key: String, onPress: (ControlInput) -> Unit) {
        scope.launch {
            val slot = slotFor(method, key)
            val now = SystemClock.uptimeMillis()
            slot.detector.onDown(now)?.let { onPress(ControlInput(method, key, it)) }
            // مؤقّت لاكتشاف الضغط الطويل أثناء الإمساك وإنهاء سلسلة النقرات
            slot.ticker?.cancel()
            slot.ticker = scope.launch {
                delay(PressDetector.LONG_PRESS_MS)
                slot.detector.tick(SystemClock.uptimeMillis())?.let { onPress(ControlInput(method, key, it)) }
            }
        }
    }

    /** رفع الزر. */
    fun up(method: ControlMethod, key: String, onPress: (ControlInput) -> Unit) {
        scope.launch {
            val slot = slotFor(method, key)
            slot.ticker?.cancel()
            slot.detector.onUp(SystemClock.uptimeMillis())?.let { onPress(ControlInput(method, key, it)) }
            slot.ticker = scope.launch {
                delay(PressDetector.MULTI_GAP_MS)
                slot.detector.tick(SystemClock.uptimeMillis())?.let { onPress(ControlInput(method, key, it)) }
            }
        }
    }

    /** ضغطة كاملة بلا نزول/رفع (أوامر AVRCP المباشرة، الحركات، الكاميرا). */
    fun single(method: ControlMethod, key: String, onPress: (ControlInput) -> Unit) = onPress(ControlInput(method, key, PressType.SINGLE))

    private suspend fun slotFor(method: ControlMethod, key: String): Slot {
        val multi = DefaultBindings.hasMultiPress(bindings.bindings(), method, key)
        val existing = slots[method to key]
        // نعيد إنشاء الكاشف إن تغيّر الربط (أُضيف أو أزيل ربط متعدد)
        if (existing != null && existing.detector.waitsForMulti == multi) return existing
        return Slot(PressDetector(waitsForMulti = multi)).also { slots[method to key] = it }
    }
}
