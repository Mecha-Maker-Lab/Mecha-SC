// رموز مفاتيح النظام ومنطق المطابقة
@file:Suppress("MagicNumber", "ReturnCount")

package com.mmlab.supercontroller.core.domain.control

/**
 * رموز الأزرار كما يعرّفها Android (KeyEvent). نكررها هنا كي تبقى طبقة المجال بلا Android وتُختبر مباشرة.
 */
object KeyCodes {
    const val DPAD_UP = 19
    const val DPAD_DOWN = 20
    const val DPAD_LEFT = 21
    const val DPAD_RIGHT = 22
    const val VOLUME_UP = 24
    const val VOLUME_DOWN = 25
    const val SPACE = 62
    const val ENTER = 66
    const val MEDIA_PLAY_PAUSE = 85
    const val MEDIA_NEXT = 87
    const val MEDIA_PREVIOUS = 88
    const val MEDIA_REWIND = 89
    const val MEDIA_FAST_FORWARD = 90
    const val PAGE_UP = 92
    const val PAGE_DOWN = 93
    const val BUTTON_A = 96
    const val BUTTON_B = 97
    const val BUTTON_L1 = 102
    const val BUTTON_R1 = 103
    const val MEDIA_PLAY = 126
    const val MEDIA_PAUSE = 127
    const val HEADSET_HOOK = 79
}

/** أسماء الحركات (المستشعرات والكاميرا) كمفاتيح ثابتة. */
object MotionKeys {
    const val TILT_FORWARD = "tilt_forward"
    const val TILT_BACK = "tilt_back"
    const val SHAKE = "shake"
    const val FLIP = "flip"
    const val NOD_DOWN = "nod_down"
    const val NOD_UP = "nod_up"
    const val TURN_LEFT = "turn_left"
    const val TURN_RIGHT = "turn_right"
    const val LONG_BLINK = "long_blink"
}

/** مفتاح الربط: طريقة + مفتاح + نوع ضغط. */
data class BindingKey(val method: ControlMethod, val key: String, val press: PressType)

/** الربط الافتراضي لكل طريقة؛ المستخدم يعدّله بوضع التعلّم أو المحرر. */
object DefaultBindings {
    private fun c(cmd: Command) = Assignment.Control(cmd)
    private fun k(m: ControlMethod, code: Int, p: PressType = PressType.SINGLE) = BindingKey(m, code.toString(), p)
    private fun k(m: ControlMethod, name: String, p: PressType = PressType.SINGLE) = BindingKey(m, name, p)

    val all: Map<BindingKey, Assignment> = buildMap {
        val bt = ControlMethod.BLUETOOTH_MEDIA
        put(k(bt, KeyCodes.MEDIA_NEXT), c(Command.NEXT))
        put(k(bt, KeyCodes.MEDIA_PREVIOUS), c(Command.PREVIOUS))
        listOf(KeyCodes.MEDIA_PLAY_PAUSE, KeyCodes.MEDIA_PLAY, KeyCodes.MEDIA_PAUSE, KeyCodes.HEADSET_HOOK)
            .forEach { put(k(bt, it), c(Command.PLAY_PAUSE)) }
        put(k(bt, KeyCodes.MEDIA_PLAY_PAUSE, PressType.LONG), Assignment.StartMika)
        put(k(bt, KeyCodes.HEADSET_HOOK, PressType.LONG), Assignment.StartMika)
        put(k(bt, KeyCodes.MEDIA_PLAY_PAUSE, PressType.DOUBLE), c(Command.LIKE))
        put(k(bt, KeyCodes.MEDIA_FAST_FORWARD), c(Command.SEEK_FORWARD))
        put(k(bt, KeyCodes.MEDIA_REWIND), c(Command.SEEK_BACK))

        val keys = ControlMethod.BLUETOOTH_KEYS
        put(k(keys, KeyCodes.DPAD_DOWN), c(Command.NEXT))
        put(k(keys, KeyCodes.DPAD_UP), c(Command.PREVIOUS))
        put(k(keys, KeyCodes.DPAD_RIGHT), c(Command.NEXT))
        put(k(keys, KeyCodes.DPAD_LEFT), c(Command.PREVIOUS))
        put(k(keys, KeyCodes.PAGE_DOWN), c(Command.NEXT))
        put(k(keys, KeyCodes.PAGE_UP), c(Command.PREVIOUS))
        put(k(keys, KeyCodes.SPACE), c(Command.PLAY_PAUSE))
        put(k(keys, KeyCodes.ENTER), c(Command.PLAY_PAUSE))
        put(k(keys, KeyCodes.BUTTON_A), c(Command.PLAY_PAUSE))
        put(k(keys, KeyCodes.BUTTON_B), Assignment.System(GlobalAction.BACK))
        put(k(keys, KeyCodes.BUTTON_R1), c(Command.NEXT))
        put(k(keys, KeyCodes.BUTTON_L1), c(Command.PREVIOUS))
        put(k(keys, KeyCodes.BUTTON_A, PressType.LONG), Assignment.StartMika)

        val vol = ControlMethod.VOLUME_BUTTONS
        put(k(vol, KeyCodes.VOLUME_DOWN), c(Command.NEXT))
        put(k(vol, KeyCodes.VOLUME_UP), c(Command.PREVIOUS))
        put(k(vol, KeyCodes.VOLUME_DOWN, PressType.LONG), c(Command.PLAY_PAUSE))

        val motion = ControlMethod.MOTION
        put(k(motion, MotionKeys.TILT_FORWARD), c(Command.NEXT))
        put(k(motion, MotionKeys.TILT_BACK), c(Command.PREVIOUS))
        put(k(motion, MotionKeys.SHAKE), c(Command.PLAY_PAUSE))
        put(k(motion, MotionKeys.FLIP), c(Command.PLAY_PAUSE))

        val head = ControlMethod.HEAD_EYE
        put(k(head, MotionKeys.NOD_DOWN), c(Command.NEXT))
        put(k(head, MotionKeys.NOD_UP), c(Command.PREVIOUS))
        put(k(head, MotionKeys.TURN_LEFT), c(Command.PREVIOUS))
        put(k(head, MotionKeys.TURN_RIGHT), c(Command.NEXT))
        put(k(head, MotionKeys.LONG_BLINK), c(Command.PLAY_PAUSE))
    }

    /** هل لهذا المفتاح ربط بضغط متعدد؟ إن لا، تُرسل الضغطة المفردة فورًا بلا انتظار. */
    fun hasMultiPress(bindings: Map<BindingKey, Assignment>, method: ControlMethod, key: String): Boolean =
        PressType.entries.any { it != PressType.SINGLE && it != PressType.LONG && BindingKey(method, key, it) in bindings }
}

/**
 * يصنّف الضغطات إلى مفرد/مزدوج/ثلاثي/طويل (منطق خالص بالأوقات بالمللي ثانية).
 * الضغط الطويل يُعلن فور تجاوز المدة؛ الضغط المتعدد يُعلن بعد مهلة الفاصل أو فور الضغطة الثالثة.
 * إن لم يكن للمفتاح ربط متعدد ([waitsForMulti] = false) تُعلن الضغطة المفردة عند الرفع مباشرة.
 */
class PressDetector(val waitsForMulti: Boolean, private val longPressMs: Long = LONG_PRESS_MS, private val multiGapMs: Long = MULTI_GAP_MS) {
    private var downAt: Long? = null
    private var longFired = false
    private var taps = 0
    private var lastUpAt = 0L

    /** نزول الزر. التكرار التلقائي (repeat) يُتجاهل: الضغط المستمر = ضغطة واحدة. */
    fun onDown(atMs: Long): PressType? {
        if (downAt != null) return null
        // ضغطة جديدة بعد انتهاء مهلة سلسلة سابقة لم تُعلن: نعلن السابقة أولًا
        val pending = flushIfExpired(atMs)
        downAt = atMs
        longFired = false
        return pending
    }

    /** رفع الزر: قد يُعلن مفردًا فورًا أو ثلاثيًا أو لا شيء (ننتظر احتمال ضغطة ثانية). */
    fun onUp(atMs: Long): PressType? {
        val start = downAt ?: return null
        downAt = null
        if (longFired) return null
        if (atMs - start >= longPressMs) return PressType.LONG.also { taps = 0 }
        taps++
        lastUpAt = atMs
        if (!waitsForMulti) return PressType.SINGLE.also { taps = 0 }
        if (taps >= 3) return PressType.TRIPLE.also { taps = 0 }
        return null
    }

    /** يُستدعى دوريًا (مؤقّت): يعلن الطويل أثناء الضغط، أو سلسلة النقرات بعد انتهاء المهلة. */
    fun tick(nowMs: Long): PressType? {
        val start = downAt
        if (start != null) {
            if (!longFired && taps == 0 && nowMs - start >= longPressMs) {
                longFired = true
                return PressType.LONG
            }
            return null
        }
        return flushIfExpired(nowMs)
    }

    private fun flushIfExpired(nowMs: Long): PressType? {
        if (taps == 0 || nowMs - lastUpAt < multiGapMs) return null
        val result = if (taps == 1) PressType.SINGLE else PressType.DOUBLE
        taps = 0
        return result
    }

    companion object {
        const val LONG_PRESS_MS = 500L
        const val MULTI_GAP_MS = 300L
    }
}

/**
 * ربط المستخدم (وضع التعلّم والمحرر)، فوق الربط الافتراضي، لكل ملف جهاز.
 * القيمة null لمفتاح تعني «معطّل عمدًا» حتى لو كان له ربط افتراضي.
 */
interface BindingRepository : BindingSource {
    val overrides: kotlinx.coroutines.flow.Flow<Map<BindingKey, Assignment?>>
    suspend fun set(key: BindingKey, assignment: Assignment?)
    suspend fun reset()
}

/** دمج الافتراضي مع تعديلات المستخدم (منطق خالص). */
object Bindings {
    fun merge(defaults: Map<BindingKey, Assignment>, overrides: Map<BindingKey, Assignment?>): Map<BindingKey, Assignment> {
        val out = defaults.toMutableMap()
        overrides.forEach { (k, v) -> if (v == null) out.remove(k) else out[k] = v }
        return out
    }

    /** ترميز نصي ثابت للحفظ والتصدير. لا يحمل أي بيانات اعتماد. */
    fun encodeKey(k: BindingKey): String = "${k.method.name}|${k.key}|${k.press.name}"

    fun decodeKey(s: String): BindingKey? {
        val p = s.split('|')
        if (p.size != 3) return null
        val m = ControlMethod.entries.firstOrNull { it.name == p[0] } ?: return null
        val press = PressType.entries.firstOrNull { it.name == p[2] } ?: return null
        if (p[1].isEmpty() || p[1].length > 64) return null
        return BindingKey(m, p[1], press)
    }

    fun encode(a: Assignment?): String = when (a) {
        null -> "none"
        is Assignment.Control -> "control:${a.command.name}"
        is Assignment.OpenApp -> "app:${a.packageName}"
        Assignment.StartMika -> "mika"
        is Assignment.System -> "system:${a.action.name}"
        is Assignment.RunAutomation -> "automation:${a.automationId}"
        is Assignment.QuickMessage -> "message:${a.targetPackage}:" + java.util.Base64.getEncoder().encodeToString(a.text.toByteArray())
    }

    /** فك الترميز؛ أي قيمة تالفة ⇒ null مع [valid]=false بدل استثناء. */
    fun decode(s: String): Pair<Boolean, Assignment?> {
        val type = s.substringBefore(':')
        val rest = s.substringAfter(':', "")
        val a: Assignment? = when (type) {
            "none" -> return true to null

            "control" -> Command.entries.firstOrNull { it.name == rest }?.let { Assignment.Control(it) }

            "app" -> rest.takeIf { PACKAGE.matches(it) }?.let { Assignment.OpenApp(it) }

            "mika" -> Assignment.StartMika

            "system" -> GlobalAction.entries.firstOrNull { it.name == rest }?.let { Assignment.System(it) }

            "automation" -> rest.takeIf { it.isNotEmpty() && it.length <= 64 }?.let { Assignment.RunAutomation(it) }

            "message" -> {
                val pkg = rest.substringBefore(':')
                val text = runCatching { String(java.util.Base64.getDecoder().decode(rest.substringAfter(':'))) }.getOrNull()
                if (PACKAGE.matches(pkg) && text != null) runCatching { Assignment.QuickMessage(pkg, text) }.getOrNull() else null
            }

            else -> null
        }
        return (a != null) to a
    }

    private val PACKAGE = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
}
