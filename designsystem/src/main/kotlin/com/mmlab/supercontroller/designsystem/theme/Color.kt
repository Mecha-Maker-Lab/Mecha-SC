package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * الرموز الدلالية للألوان. المحايدات (الحبر والورق) هوية MMLab المشتركة،
 * واللون المميّز (العنابي الداكن) وأصفر ميكا خاصان بـ Super Controller. كل زوج مستخدم مختبر في ContrastTest وفق WCAG AA.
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
    val NavySurface = Color(0xFF141C2E)
    val NavyMuted = Color(0xFF1C2640)
    val PaperText = Color(0xFFFFFDF7)
    val MutedDark = Color(0xFFB5B2AA)
    val MutedNavy = Color(0xFFB7BDCC)
    val BorderDark = Color(0xFF8C8981)
    val BorderNavy = Color(0xFF8A93AB)
    val FocusDark = Color(0xFF8FB0F5)

    // اللون المميّز: عنابي داكن، ونسخة وردية فاتحة مشتقة للداكن تحقق التباين على الأسود والكحلي
    val Maroon = Color(0xFF6A2436)
    val MaroonLight = Color(0xFFF2A7B8)
    val MaroonSoft = Color(0xFFF6E6EA)
    val MaroonSoftDark = Color(0xFF3A1820)

    // الإبراز: أصفر عين ميكا (للمؤشرات والتركيز البصري، لا للنص على الورق)
    val MikaYellow = Color(0xFFFFC928)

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

/** السمة الفاتحة (ورق). */
val LightOzColors = OzColors(
    background = Palette.Paper, surface = Palette.White, surfaceMuted = Color(0xFFF3F0E6),
    ink = Palette.Ink, inkMuted = Palette.InkMuted, border = Palette.Ink, divider = Palette.Ink,
    accent = Palette.Maroon, onAccent = Palette.Paper, accentSoft = Palette.MaroonSoft, focus = Palette.Focus,
    success = Palette.Success, warning = Palette.Warning, error = Palette.Error, info = Palette.Info,
    disabled = Palette.InkMuted, pressed = Palette.MaroonSoft, hovered = Color(0xFFEDEAE0), selected = Palette.MaroonSoft,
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
    success = if (isDark) Color(0xFFC8F5D3) else Color(0xFF1E6B36),
    warning = if (isDark) Palette.MikaYellow else Color(0xFF6A3800),
    error = if (isDark) Color(0xFFFF8F85) else Color(0xFF8C1D17),
    info = if (isDark) Color(0xFFC2D7FB) else Color(0xFF143A75),
)

val LocalOzColors = staticCompositionLocalOf { LightOzColors }
