@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.hid

import com.mmlab.supercontroller.core.devices.pad.PadButton
import com.mmlab.supercontroller.core.devices.pad.PadState

/** زر الفأرة. */
enum class MouseButton(val bit: Int) { LEFT(1), RIGHT(2), MIDDLE(4) }

/** مفاتيح مسمّاة: (رمز HID، المعدِّلات). العرض التقديمي يستعمل الأسهم وF5 وEsc وB. */
enum class PcKey(val usage: Int, val mods: Int = 0) {
    ENTER(0x28),
    ESCAPE(0x29),
    BACKSPACE(0x2A),
    TAB(0x2B),
    SPACE(0x2C),
    DELETE(0x4C),
    UP(0x52),
    DOWN(0x51),
    LEFT(0x50),
    RIGHT(0x4F),
    PAGE_UP(0x4B),
    PAGE_DOWN(0x4E),
    HOME(0x4A),
    END(0x4D),
    F5(0x3E),
    BLACK_SCREEN(0x05),
}

/** اختصارات Windows وLinux الشائعة (على Mac يقابل Ctrl مفتاح Command). */
enum class PcShortcut(val usage: Int, val mods: Int) {
    COPY(0x06, Hid.CTRL),
    PASTE(0x19, Hid.CTRL),
    CUT(0x1B, Hid.CTRL),
    UNDO(0x1D, Hid.CTRL),
    SELECT_ALL(0x04, Hid.CTRL),
    SWITCH_WINDOW(0x2B, Hid.ALT),
    CLOSE_WINDOW(0x3D, Hid.ALT),
    SHOW_DESKTOP(0x07, Hid.GUI),
    LOCK(0x0F, Hid.GUI),
}

/** مفاتيح الوسائط (Consumer Control). */
enum class MediaKey(val usage: Int) {
    PLAY_PAUSE(0xCD),
    NEXT(0xB5),
    PREVIOUS(0xB6),
    VOLUME_UP(0xE9),
    VOLUME_DOWN(0xEA),
    MUTE(0xE2),
}

/** أمر للكمبيوتر من لوحة اللمس أو لوحة المفاتيح أو الريموت. */
sealed interface PcCommand {
    data class Move(val dx: Int, val dy: Int) : PcCommand
    data class Click(val button: MouseButton = MouseButton.LEFT) : PcCommand
    data class Scroll(val amount: Int) : PcCommand
    data class Type(val text: String) : PcCommand
    data class Key(val key: PcKey) : PcCommand
    data class Shortcut(val shortcut: PcShortcut) : PcCommand
    data class Media(val key: MediaKey) : PcCommand
}

/** تقرير HID واحد: المعرّف والبيانات. */
class HidReport(val id: Int, val data: ByteArray)

/**
 * لوحة مفاتيح وفأرة ووسائط في جهاز HID واحد (خالص، يُختبر وحده). المفاتيح تُرسل كمواقع على لوحة
 * إنجليزية (US): الحروف من لغات أخرى لا تُكتب، ويُكشف عنها لشرح السبب للمستخدم.
 */
object Hid {
    const val CTRL = 0x01
    const val SHIFT = 0x02
    const val ALT = 0x04
    const val GUI = 0x08

    const val KEYBOARD = 1
    const val MOUSE = 2
    const val CONSUMER = 3
    const val GAMEPAD = 4

    /** واصف التقارير: لوحة مفاتيح (1)، فأرة نسبية بعجلة (2)، تحكم الوسائط (3)، يد ألعاب (4). */
    val DESCRIPTOR: ByteArray = intArrayOf(
        // لوحة المفاتيح: المعدِّلات، بايت محجوز، ستة مفاتيح
        0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, 0x85, KEYBOARD,
        0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x08, 0x81, 0x02,
        0x95, 0x01, 0x75, 0x08, 0x81, 0x01,
        0x95, 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65, 0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81, 0x00,
        0xC0,
        // الفأرة: ثلاثة أزرار، ثم X وY والعجلة (-127..127)
        0x05, 0x01, 0x09, 0x02, 0xA1, 0x01, 0x85, MOUSE, 0x09, 0x01, 0xA1, 0x00,
        0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01, 0x95, 0x03, 0x75, 0x01, 0x81, 0x02,
        0x95, 0x01, 0x75, 0x05, 0x81, 0x01,
        0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38, 0x15, 0x81, 0x25, 0x7F, 0x75, 0x08, 0x95, 0x03, 0x81, 0x06,
        0xC0, 0xC0,
        // الوسائط: رمز واحد من 16 بت
        0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01, 0x85, CONSUMER,
        0x15, 0x00, 0x26, 0xFF, 0x03, 0x19, 0x00, 0x2A, 0xFF, 0x03, 0x75, 0x10, 0x95, 0x01, 0x81, 0x00,
        0xC0,
        // يد الألعاب: 16 زرًا بترتيب Linux وAndroid، ثم الأسهم، ثم العصوان (0..255)، ثم الزنادان
        0x05, 0x01, 0x09, 0x05, 0xA1, 0x01, 0x85, GAMEPAD,
        0x05, 0x09, 0x19, 0x01, 0x29, 0x10, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x10, 0x81, 0x02,
        0x05, 0x01, 0x09, 0x39, 0x15, 0x00, 0x25, 0x07, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x65, 0x14, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
        0x65, 0x00, 0x45, 0x00, 0x75, 0x04, 0x95, 0x01, 0x81, 0x01,
        0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x04, 0x81, 0x02,
        0x05, 0x02, 0x09, 0xC5, 0x09, 0xC4, 0x75, 0x08, 0x95, 0x02, 0x81, 0x02,
        0xC0,
    ).map { it.toByte() }.toByteArray()

    private const val MAX_STEP = 127

    /** تقارير الأمر بالترتيب (كل ضغطة يتبعها إفلات). */
    fun reports(c: PcCommand): List<HidReport> = when (c) {
        is PcCommand.Move -> steps(c.dx, c.dy).map { (x, y) -> mouse(0, x, y, 0) }
        is PcCommand.Click -> listOf(mouse(c.button.bit, 0, 0, 0), mouse(0, 0, 0, 0))
        is PcCommand.Scroll -> listOf(mouse(0, 0, 0, c.amount.coerceIn(-MAX_STEP, MAX_STEP)))
        is PcCommand.Type -> c.text.mapNotNull { keyOf(it) }.flatMap { (usage, mods) -> press(usage, mods) }
        is PcCommand.Key -> press(c.key.usage, c.key.mods)
        is PcCommand.Shortcut -> press(c.shortcut.usage, c.shortcut.mods)
        is PcCommand.Media -> listOf(consumer(c.key.usage), consumer(0))
    }

    /** الحروف التي لا تُكتب (غير موجودة على لوحة US). */
    fun unsupported(text: String): Set<Char> = text.filter { keyOf(it) == null }.toSet()

    /** حالة اليد كاملة: الأزرار، والأسهم، والعصوان، والزنادان. */
    fun gamepad(s: PadState): HidReport {
        val bits = s.pressed.filter { it.usage > 0 }.fold(0) { m, b -> m or (1 shl (b.usage - 1)) }
        fun axis(v: Float) = (AXIS_CENTER + v.coerceIn(-1f, 1f) * MAX_STEP).toInt().toByte()
        fun trigger(b: PadButton) = (if (b in s.pressed) AXIS_MAX else 0).toByte()
        return HidReport(
            GAMEPAD,
            byteArrayOf(
                bits.toByte(),
                (bits shr 8).toByte(),
                hat(s.pressed).toByte(),
                axis(s.lx),
                axis(s.ly),
                axis(s.rx),
                axis(s.ry),
                trigger(PadButton.L2),
                trigger(PadButton.R2),
            ),
        )
    }

    // الأسهم اتجاه واحد من ثمانية مع عقارب الساعة من الأعلى؛ و8 = بلا ضغط
    private fun hat(p: Set<PadButton>): Int {
        val x = (if (PadButton.RIGHT in p) 1 else 0) - (if (PadButton.LEFT in p) 1 else 0)
        val y = (if (PadButton.DOWN in p) 1 else 0) - (if (PadButton.UP in p) 1 else 0)
        return HAT.indexOf(x to y).takeIf { it >= 0 } ?: HAT.size
    }

    private val HAT = listOf(0 to -1, 1 to -1, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1)
    private const val AXIS_CENTER = 128
    private const val AXIS_MAX = 255

    /** مفاتيح ممسوكة معًا (ستة على الأكثر كما يسمح التقرير). */
    fun held(usages: List<Int>, mods: Int): HidReport {
        val keys = usages.distinct().take(MAX_KEYS)
        return HidReport(KEYBOARD, ByteArray(MAX_KEYS + 2) { i -> if (i == 0) mods.toByte() else keys.getOrNull(i - 2)?.toByte() ?: 0 })
    }

    private const val MAX_KEYS = 6

    /** حركة الفأرة مع أزرارها الممسوكة. */
    fun pointer(buttons: Int, dx: Int, dy: Int): HidReport = mouse(buttons, dx.coerceIn(-MAX_STEP, MAX_STEP), dy.coerceIn(-MAX_STEP, MAX_STEP), 0)

    private fun press(usage: Int, mods: Int) = listOf(keyboard(mods, usage), keyboard(0, 0))

    private fun keyboard(mods: Int, usage: Int) = HidReport(KEYBOARD, byteArrayOf(mods.toByte(), 0, usage.toByte(), 0, 0, 0, 0, 0))

    private fun mouse(buttons: Int, dx: Int, dy: Int, wheel: Int) = HidReport(MOUSE, byteArrayOf(buttons.toByte(), dx.toByte(), dy.toByte(), wheel.toByte()))

    private fun consumer(usage: Int) = HidReport(CONSUMER, byteArrayOf(usage.toByte(), (usage shr 8).toByte()))

    // الحركة الكبيرة تُقسَّم إلى خطوات لا تتجاوز 127
    private fun steps(dx: Int, dy: Int): List<Pair<Int, Int>> {
        val n = maxOf(1, (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) + MAX_STEP - 1) / MAX_STEP)
        return (1..n).map { i -> (dx * i / n - dx * (i - 1) / n) to (dy * i / n - dy * (i - 1) / n) }
    }

    /** موقع الحرف على لوحة US: (الرمز، المعدِّلات) أو null. */
    fun keyOf(ch: Char): Pair<Int, Int>? = when (ch) {
        in 'a'..'z' -> (0x04 + (ch - 'a')) to 0
        in 'A'..'Z' -> (0x04 + (ch - 'A')) to SHIFT
        in '1'..'9' -> (0x1E + (ch - '1')) to 0
        '0' -> 0x27 to 0
        '\n' -> 0x28 to 0
        '\t' -> 0x2B to 0
        ' ' -> 0x2C to 0
        else -> SYMBOLS[ch]
    }

    private val SYMBOLS: Map<Char, Pair<Int, Int>> = buildMap {
        "-=[]\\;'`,./".forEachIndexed { i, c -> put(c, intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)[i] to 0) }
        "_+{}|:\"~<>?".forEachIndexed { i, c -> put(c, intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)[i] to SHIFT) }
        "!@#$%^&*()".forEachIndexed { i, c -> put(c, (0x1E + i) to SHIFT) }
    }
}
