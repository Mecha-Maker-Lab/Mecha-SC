package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * الرموز الدلالية للألوان. المحايدات (الحبر والورق) هوية MMLab المشتركة،
 * واللون المميّز (العنابي الداكن) وأصفر ميكا خاصان بـ Mecha 0. كل زوج مستخدم مختبر في ContrastTest وفق WCAG AA.
 */
@Immutable
data class OzColors(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val ink: Color,
    val inkMuted: Color,
    val border: Color,
    val divider: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val focus: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val info: Color,
    val disabled: Color,
    val pressed: Color,
    val hovered: Color,
    val selected: Color,
    val isDark: Boolean,
) {
    /**
     * الشريط العلوي: حبري بنص ورقي في الفاتح. في الداكن يصبح سطحًا داكنًا بنص فاتح وحد سفلي،
     * لأن شريطًا فاتحًا فوق الأسود يبهر العين ليلًا في السيارة (الداكن مصمَّم وليس معكوسًا).
     */
    val bar: Color get() = if (isDark) surface else ink
    val onBar: Color get() = if (isDark) ink else background

    /** لوح العنابي (الأزرار الرئيسية وحواف الدرع) والنص فوقه. */
    val plate: Color get() = Palette.MaroonPlate
    val onPlate: Color get() = Palette.PaperText

    /** ضوء التشغيل: أصفر عين ميكا. للمفعّل والمهم فقط، وداخل فتحة داكنة دائمًا كي يظهر في الفاتح أيضًا. */
    val power: Color get() = Palette.MikaYellow
    val slot: Color get() = Palette.Slot

    /** الهولوغرام: لميكا والبحث فقط. */
    val holo: Color get() = Palette.Holo

    /** حافة اللوح المضيئة وظله (ضوء واحد من الأعلى). */
    val edgeLight: Color get() = if (isDark) Palette.EdgeLight else Palette.White
    val edgeDark: Color get() = if (isDark) Palette.EdgeDark else Palette.EdgeSteel
}

/** القيم الخام في مكان واحد. */
object Palette {
    // المحايدات المشتركة — الفاتح (ورق)
    val Paper = Color(0xFFFFFDF7)
    val Ink = Color(0xFF16161A)
    val White = Color(0xFFFFFFFF)
    val InkMuted = Color(0xFF56544E)
    val Focus = Color(0xFF1F4FB8)

    // المحايدات — الداكن: أسود خالص، وليل كحلي (المرساة الكحلية لهوية Super Controller)
    val PureBlack = Color(0xFF000000)
    val PureBlackSurface = Color(0xFF121214)
    val Navy = Color(0xFF0B1120)
    val NavySurface = Color(0xFF16223B)
    val NavyMuted = Color(0xFF1D2B49)
    val PaperText = Color(0xFFFFFDF7)
    val MutedDark = Color(0xFFB5B2AA)
    val MutedNavy = Color(0xFFB7BDCC)
    val BorderDark = Color(0xFF8C8981)
    val BorderNavy = Color(0xFF8A93AB)
    val FocusDark = Color(0xFF8FB0F5)

    // اللون المميّز: عنابي داكن، ونسخة وردية فاتحة مشتقة للداكن تحقق التباين على الأسود والكحلي
    val Maroon = Color(0xFF6A2436)
    val MaroonLight = Color(0xFFF2A7B8)
    val MaroonPlate = Color(0xFF7A2A40)
    val MaroonDeep = Color(0xFF3E1220)
    val MaroonSoft = Color(0xFFF6E6EA)
    val MaroonSoftDark = Color(0xFF3A1820)

    // الإبراز: أصفر عين ميكا (للمؤشرات والتركيز البصري، لا للنص على الورق)
    val MikaYellow = Color(0xFFFFC928)

    // الهولوغرام السماوي، وفتحات الأضواء، وحواف الألواح
    val Holo = Color(0xFF63D6FF)
    val Slot = Color(0xFF05080F)
    val EdgeLight = Color(0xFF6D8FB8)
    val EdgeDark = Color(0xFF04070D)
    val EdgeSteel = Color(0xFF4A5670)

    // الفاتح المعدني: فولاذ رمادي بلا أبيض صريح
    val Steel = Color(0xFFC9CFD9)
    val SteelSurface = Color(0xFFDDE2EA)
    val SteelMuted = Color(0xFFD0D6E0)
    val SteelInk = Color(0xFF0F1828)
    val SteelInkMuted = Color(0xFF353F52)
    val SteelBorder = Color(0xFF3A4760)

    // ألوان الحالة: التحذير برتقالي محروق كي لا يُخلط بالعنابي ولا بالخطأ
    val Success = Color(0xFF2E7D46)
    val SuccessDark = Color(0xFF9EE6B0)
    val Error = Color(0xFFB3261E)
    val ErrorDark = Color(0xFFF28B82)
    val Info = Color(0xFF245FB0)
    val InfoDark = Color(0xFF8AB4F8)
    val Warning = Color(0xFF8A4B00)
    val WarningDark = Color(0xFFFFC46B)
}

/** السمة الفاتحة (فولاذ رمادي). */
val LightOzColors = OzColors(
    background = Palette.Steel, surface = Palette.SteelSurface, surfaceMuted = Palette.SteelMuted,
    ink = Palette.SteelInk, inkMuted = Palette.SteelInkMuted, border = Palette.SteelBorder, divider = Palette.SteelBorder,
    accent = Palette.Maroon, onAccent = Palette.Paper, accentSoft = Color(0xFFE3CBD2), focus = Palette.Focus,
    success = Color(0xFF14502A), warning = Color(0xFF6A3800), error = Color(0xFF8C1D17), info = Color(0xFF1A3A9C),
    disabled = Palette.SteelInkMuted, pressed = Color(0xFFE3CBD2), hovered = Color(0xFFD5DAE3), selected = Color(0xFFE3CBD2),
    isDark = false,
)

/** الداكن بنمط "أسود خالص". */
val PureBlackOzColors = OzColors(
    background = Palette.PureBlack, surface = Palette.PureBlackSurface, surfaceMuted = Color(0xFF1C1C1F),
    ink = Palette.PaperText, inkMuted = Palette.MutedDark, border = Palette.BorderDark, divider = Palette.BorderDark,
    accent = Palette.MaroonLight, onAccent = Palette.PureBlack, accentSoft = Palette.MaroonSoftDark, focus = Palette.FocusDark,
    success = Palette.SuccessDark, warning = Palette.WarningDark, error = Palette.ErrorDark, info = Palette.InfoDark,
    disabled = Palette.MutedDark, pressed = Palette.MaroonSoftDark, hovered = Color(0xFF1E1E22), selected = Palette.MaroonSoftDark,
    isDark = true,
)

/** الداكن بنمط "ليل كحلي" (الافتراضي للداكن). */
val NavyNightOzColors = PureBlackOzColors.copy(
    background = Palette.Navy,
    surface = Palette.NavySurface,
    surfaceMuted = Palette.NavyMuted,
    inkMuted = Palette.MutedNavy,
    border = Palette.BorderNavy,
    divider = Palette.BorderNavy,
    onAccent = Palette.Navy,
    hovered = Color(0xFF1A2338),
)

/**
 * تباين عالٍ: النص الثانوي يصبح بلون النص الأساسي والحدود بلون الحبر، فيتحقق 7:1 على الأقل للنص.
 */
fun OzColors.highContrast(): OzColors = copy(
    inkMuted = ink,
    border = ink,
    divider = ink,
    accent = if (isDark) Color(0xFFFFD6DF) else Color(0xFF4A1625),
    success = if (isDark) Color(0xFFC8F5D3) else Color(0xFF0F4422),
    warning = if (isDark) Palette.MikaYellow else Color(0xFF582E00),
    error = if (isDark) Color(0xFFFF8F85) else Color(0xFF7A1030),
    info = if (isDark) Color(0xFFC2D7FB) else Color(0xFF0A18B4),
)

val LocalOzColors = staticCompositionLocalOf { LightOzColors }
