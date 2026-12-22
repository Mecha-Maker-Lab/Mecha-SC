// رموز مفاتيح النظام ومنطق المطابقة
@file:Suppress("MagicNumber", "ReturnCount")

package com.mmlab.mechasm.core.domain.control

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
    const val MEDIA_PLAY = 126
    const val MEDIA_PAUSE = 127
    const val HEADSET_HOOK = 79
}

/** مفتاح الربط: طريقة + زر + نوع ضغط. */
data class BindingKey(val method: ControlMethod, val key: String, val press: PressType)

/** الربط الجاهز، وهو نفسه على كل زر كي يسهل حفظه؛ والمستخدم يغيّره من شاشة الطريقة. */
object DefaultBindings {
    /** ضغطة = التالي، ضغطتان = إعجاب، ثلاث = السابق، مطوّلة = إيقاف/تشغيل. */
    val standard: Map<PressType, Command> = mapOf(
        PressType.SINGLE to Command.NEXT,
        PressType.DOUBLE to Command.LIKE,
        PressType.TRIPLE to Command.PREVIOUS,
        PressType.LONG to Command.PLAY_PAUSE,
    )

    val all: Map<BindingKey, Command> = buildMap {
        fun one(m: ControlMethod, code: Int, cmd: Command, p: PressType = PressType.SINGLE) = put(BindingKey(m, code.toString(), p), cmd)
        fun full(m: ControlMethod, vararg codes: Int) = codes.forEach { code -> standard.forEach { (p, cmd) -> one(m, code, cmd, p) } }

        full(ControlMethod.VOLUME_BUTTONS, KeyCodes.VOLUME_DOWN, KeyCodes.VOLUME_UP)

        val bt = ControlMethod.BLUETOOTH
        full(bt, KeyCodes.MEDIA_NEXT, KeyCodes.MEDIA_PLAY_PAUSE, KeyCodes.MEDIA_PLAY, KeyCodes.MEDIA_PAUSE, KeyCodes.HEADSET_HOOK, KeyCodes.ENTER)
        // الريموت الصغير يرسل غالبًا زر صوت
        full(bt, KeyCodes.VOLUME_UP, KeyCodes.VOLUME_DOWN)
        // زر «السابق» في السيارة أو السماعة يعمل كما هو مكتوب عليه
        one(bt, KeyCodes.MEDIA_PREVIOUS, Command.PREVIOUS)
        one(bt, KeyCodes.MEDIA_FAST_FORWARD, Command.SEEK_FORWARD)
        one(bt, KeyCodes.MEDIA_REWIND, Command.SEEK_BACK)
        listOf(KeyCodes.DPAD_DOWN, KeyCodes.DPAD_RIGHT, KeyCodes.PAGE_DOWN).forEach { one(bt, it, Command.NEXT) }
        listOf(KeyCodes.DPAD_UP, KeyCodes.DPAD_LEFT, KeyCodes.PAGE_UP).forEach { one(bt, it, Command.PREVIOUS) }
        one(bt, KeyCodes.SPACE, Command.PLAY_PAUSE)
    }

    /** الأزرار التي تعمل بالضغطات الأربع: تغيير عمل «الضغطتين» مثلًا يشملها كلها. */
    fun mainKeys(method: ControlMethod): Set<String> = all.keys.filter { it.method == method && it.press == PressType.TRIPLE }.map { it.key }.toSet()

    /** عمل كل ضغطة على أزرار الطريقة الرئيسية كما يراه المستخدم. */
    fun presses(method: ControlMethod, bindings: Map<BindingKey, Command>): Map<PressType, Command?> {
        val key = mainKeys(method).firstOrNull() ?: return emptyMap()
        return PressType.entries.associateWith { bindings[BindingKey(method, key, it)] }
    }

    /** هل لهذا الزر ربط بضغط متعدد؟ إن لا، تُرسل الضغطة المفردة فورًا بلا انتظار. */
    fun hasMultiPress(bindings: Map<BindingKey, Command>, method: ControlMethod, key: String): Boolean =
        listOf(PressType.DOUBLE, PressType.TRIPLE).any { BindingKey(method, key, it) in bindings }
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
 * ربط المستخدم فوق الربط الجاهز.
 * القيمة null لزر تعني «بلا عمل» حتى لو كان له ربط جاهز.
 */
interface BindingRepository : BindingSource {
    val overrides: kotlinx.coroutines.flow.Flow<Map<BindingKey, Command?>>
    suspend fun set(key: BindingKey, command: Command?)

    /** يعيد الربط الجاهز لطريقة واحدة، أو للكل. */
    suspend fun reset(method: ControlMethod? = null)
}

/** دمج الجاهز مع تعديلات المستخدم، وترميزها النصي للحفظ (منطق خالص). */
object Bindings {
    private const val NONE = "none"
    private const val MAX_KEY = 64

    fun merge(defaults: Map<BindingKey, Command>, overrides: Map<BindingKey, Command?>): Map<BindingKey, Command> {
        val out = defaults.toMutableMap()
        overrides.forEach { (k, v) -> if (v == null) out.remove(k) else out[k] = v }
        return out
    }

    fun encodeKey(k: BindingKey): String = "${k.method.name}|${k.key}|${k.press.name}"

    fun decodeKey(s: String): BindingKey? {
        val p = s.split('|')
        if (p.size != 3) return null
        val m = ControlMethod.entries.firstOrNull { it.name == p[0] } ?: return null
        val press = PressType.entries.firstOrNull { it.name == p[2] } ?: return null
        if (p[1].isEmpty() || p[1].length > MAX_KEY) return null
        return BindingKey(m, p[1], press)
    }

    fun encode(command: Command?): String = command?.name ?: NONE

    /** فك الترميز؛ أي قيمة تالفة ⇒ false بدل استثناء. */
    fun decode(s: String): Pair<Boolean, Command?> {
        val command = Command.entries.firstOrNull { it.name == s }
        return (command != null || s == NONE) to command
    }
}
