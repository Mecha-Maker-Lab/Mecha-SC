@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.devices.pad

import com.mmlab.supercontroller.core.devices.hid.Hid
import com.mmlab.supercontroller.core.devices.hid.MouseButton
import com.mmlab.supercontroller.core.devices.hid.PcKey
import kotlinx.serialization.Serializable

/** أزرار اليد بمواقعها لا بأسمائها، و[usage] رقم الزر في تقرير HID (صفر = من عصا الاتجاهات). */
enum class PadButton(val usage: Int) {
    SOUTH(1),
    EAST(2),
    WEST(4),
    NORTH(5),
    L1(7),
    R1(8),
    L2(9),
    R2(10),
    SELECT(11),
    START(12),
    HOME(13),
    L3(14),
    R3(15),
    UP(0),
    DOWN(0),
    LEFT(0),
    RIGHT(0),
}

/** أجزاء اليد على الشاشة؛ كل جزء يُحرَّك ويُكبَّر وحده. */
enum class PadPart(val buttons: List<PadButton>) {
    STICK_L(emptyList()),
    STICK_R(emptyList()),
    DPAD(listOf(PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT)),
    FACE(listOf(PadButton.NORTH, PadButton.SOUTH, PadButton.WEST, PadButton.EAST)),
    L1(listOf(PadButton.L1)),
    L2(listOf(PadButton.L2)),
    R1(listOf(PadButton.R1)),
    R2(listOf(PadButton.R2)),
    L3(listOf(PadButton.L3)),
    R3(listOf(PadButton.R3)),
    SELECT(listOf(PadButton.SELECT)),
    START(listOf(PadButton.START)),
    HOME(listOf(PadButton.HOME)),
}

/** ترتيب الأزرار: تخطيط PlayStation أو Xbox (الرسم من تصميمنا). */
enum class PadStyle { PLAYSTATION, XBOX }

/** موقع مركز الجزء كنسبة من الشاشة، وحجمه. */
@Serializable
data class PadSpot(val x: Float, val y: Float, val scale: Float = 1f) {
    fun moved(dx: Float, dy: Float) = copy(x = (x + dx).coerceIn(EDGE, 1 - EDGE), y = (y + dy).coerceIn(EDGE, 1 - EDGE))

    fun resized(by: Float) = copy(scale = (scale + by).coerceIn(MIN_SCALE, MAX_SCALE))

    companion object {
        const val MIN_SCALE = 0.6f
        const val MAX_SCALE = 1.6f
        private const val EDGE = 0.04f
    }
}

/** ما تمسكه الأصابع الآن. العصي من -1 إلى 1، وY الموجب للأسفل كما في HID. */
data class PadState(val pressed: Set<PadButton> = emptySet(), val lx: Float = 0f, val ly: Float = 0f, val rx: Float = 0f, val ry: Float = 0f)

/** ما يرسله الزر: زر يد، أو مفتاح لوحة مفاتيح، أو زر فأرة. */
sealed interface PadTarget {
    val code: String

    data class Pad(val button: PadButton) : PadTarget {
        override val code get() = "pad:${button.name}"
    }

    /** [usage] رمز المفتاح، أو صفر لمعدِّل وحده (Shift أو Ctrl). */
    data class Key(val name: String, val usage: Int, val mods: Int = 0) : PadTarget {
        override val code get() = "key:$name"
    }

    data class Mouse(val button: MouseButton) : PadTarget {
        override val code get() = "mouse:${button.name}"
    }

    companion object {
        /** المفاتيح المعروضة للاختيار: المعدِّلات، ثم المفاتيح المسمّاة، ثم الحروف والأرقام. */
        val keys: List<Key> = listOf(Key("SHIFT", 0, Hid.SHIFT), Key("CTRL", 0, Hid.CTRL), Key("ALT", 0, Hid.ALT)) +
            PcKey.entries.filter { it != PcKey.BLACK_SCREEN }.map { Key(it.name, it.usage) } +
            (('a'..'z') + ('0'..'9')).mapNotNull { c -> Hid.keyOf(c)?.let { Key(c.uppercase(), it.first) } }

        fun parse(code: String): PadTarget? {
            val name = code.substringAfter(':')
            return when (code.substringBefore(':')) {
                "pad" -> PadButton.entries.firstOrNull { it.name == name }?.let { Pad(it) }
                "key" -> keys.firstOrNull { it.name == name }
                "mouse" -> MouseButton.entries.firstOrNull { it.name == name }?.let { Mouse(it) }
                else -> null
            }
        }
    }
}

/**
 * ملف لعبة أو تطبيق: الشكل، وما يرسله كل زر، ومواقع الأجزاء لكل اتجاه.
 * [keyboard]: العصا اليسرى ترسل WASD واليمنى تحرّك الفأرة، للألعاب التي لا تقبل يدًا.
 */
@Serializable
data class PadProfile(
    val id: String,
    val name: String = "",
    val style: PadStyle = PadStyle.PLAYSTATION,
    val keyboard: Boolean = false,
    val map: Map<PadButton, String> = emptyMap(),
    val portrait: Map<PadPart, PadSpot> = emptyMap(),
    val landscape: Map<PadPart, PadSpot> = emptyMap(),
    val tilt: Boolean = false,
    val vibrate: Boolean = true,
) {
    fun target(b: PadButton): PadTarget = map[b]?.let { PadTarget.parse(it) } ?: PadDefaults.target(b, keyboard)

    fun spots(wide: Boolean): Map<PadPart, PadSpot> = PadDefaults.spots(style, wide) + if (wide) landscape else portrait

    fun withSpot(wide: Boolean, part: PadPart, spot: PadSpot) =
        if (wide) copy(landscape = landscape + (part to spot)) else copy(portrait = portrait + (part to spot))
}

/** كل ملفات اليد، والكمبيوتر المختار آخر مرة. */
@Serializable
data class PadData(val profiles: List<PadProfile> = listOf(PadProfile(FIRST)), val current: String = "", val address: String = "", val computer: String = "") {
    val profile: PadProfile get() = profiles.firstOrNull { it.id == current } ?: profiles.first()

    fun withProfile(p: PadProfile) = copy(profiles = profiles.map { if (it.id == p.id) p else it })

    companion object {
        /** معرّف الملف الجاهز؛ اسمه يأتي من الترجمة. */
        const val FIRST = "main"
    }
}
