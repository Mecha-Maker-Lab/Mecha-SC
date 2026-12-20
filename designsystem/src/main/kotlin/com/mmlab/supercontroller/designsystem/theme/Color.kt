package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * الرموز الدلالية للألوان. المحايدات (الحبر والورق) هوية MMLab المشتركة،
 * واللون المميّز (بنفسجي الإشارة) خاص بـ Super Controller. كل زوج مستخدم مختبر في ContrastTest وفق WCAG AA.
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
    // المحايدات المشتركة — الفاتح
    val Paper = Color(0xFFFFFDF7)
    val Ink = Color(0xFF16161A)
    val White = Color(0xFFFFFFFF)
    val InkMuted = Color(0xFF56544E)
    val Focus = Color(0xFF1F4FB8)

    // المحايدات — الداكن (نمطان)
    val PureBlack = Color(0xFF000000)
    val PureBlackSurface = Color(0xFF121214)
    val SoftBlack = Color(0xFF0F0F11)
    val SoftBlackSurface = Color(0xFF1A1A1E)
    val PaperText = Color(0xFFFFFDF7)
    val MutedDark = Color(0xFFB5B2AA)
    val BorderDark = Color(0xFF8C8981)
    val FocusDark = Color(0xFF8FB0F5)

    // اللون المميّز لـ Super Controller: بنفسجي الإشارة (Signal Violet). مختلف بوضوح عن بترولي OzCar وزيتوني إتمام
    // وعن أخضر النجاح وأزرق المعلومات وتوتي التحذير. ونسخة أفتح مشتقة للداكن تحقق التباين على الأسودين.
    val Violet = Color(0xFF5A3DB5)
    val VioletLight = Color(0xFFB9A6F5)
    val VioletSoft = Color(0xFFECE7FA)
    val VioletSoftDark = Color(0xFF241B40)

    // ألوان الحالة مشتقة من نغمة اللون المميّز مع الحفاظ على تدرجها المعروف؛ التحذير توتي لا كهرماني
    val Success = Color(0xFF2E7D46)
    val SuccessDark = Color(0xFF9EE6B0)
    val Error = Color(0xFFB3261E)
    val ErrorDark = Color(0xFFF28B82)
    val Info = Color(0xFF245FB0)
    val InfoDark = Color(0xFF8AB4F8)
    val Warning = Color(0xFFA12C6E)
    val WarningDark = Color(0xFFF08CC8)
}

/** السمة الفاتحة. */
val LightOzColors = OzColors(
    background = Palette.Paper, surface = Palette.White, surfaceMuted = Color(0xFFF3F0E6),
    ink = Palette.Ink, inkMuted = Palette.InkMuted, border = Palette.Ink, divider = Palette.Ink,
    accent = Palette.Violet, onAccent = Palette.Paper, accentSoft = Palette.VioletSoft, focus = Palette.Focus,
    success = Palette.Success, warning = Palette.Warning, error = Palette.Error, info = Palette.Info,
    disabled = Palette.InkMuted, pressed = Palette.VioletSoft, hovered = Color(0xFFEDEAE0), selected = Palette.VioletSoft,
    isDark = false,
)

/** الداكن بنمط "أسود خالص" (الافتراضي). */
val PureBlackOzColors = OzColors(
    background = Palette.PureBlack, surface = Palette.PureBlackSurface, surfaceMuted = Color(0xFF1C1C1F),
    ink = Palette.PaperText, inkMuted = Palette.MutedDark, border = Palette.BorderDark, divider = Palette.BorderDark,
    accent = Palette.VioletLight, onAccent = Palette.PureBlack, accentSoft = Palette.VioletSoftDark, focus = Palette.FocusDark,
    success = Palette.SuccessDark, warning = Palette.WarningDark, error = Palette.ErrorDark, info = Palette.InfoDark,
    disabled = Palette.MutedDark, pressed = Palette.VioletSoftDark, hovered = Color(0xFF1E1E22), selected = Palette.VioletSoftDark,
    isDark = true,
)

/** الداكن بنمط "أسود ناعم". */
val SoftBlackOzColors = PureBlackOzColors.copy(
    background = Palette.SoftBlack,
    surface = Palette.SoftBlackSurface,
    surfaceMuted = Color(0xFF232328),
    hovered = Color(0xFF26262B),
)

val LocalOzColors = staticCompositionLocalOf { LightOzColors }
