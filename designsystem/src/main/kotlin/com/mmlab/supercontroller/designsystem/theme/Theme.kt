package com.mmlab.supercontroller.designsystem.theme

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** تتوقف الحركة الزخرفية عند إيقاف الحركة في النظام أو عند تفعيل توفير البطارية. */
@Composable
fun systemReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember { reducedMotion(ctx) }
}

fun reducedMotion(ctx: Context): Boolean {
    val scale = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    val saver = ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    // الهواتف محدودة الذاكرة تأخذ الوضع الخفيف تلقائيًا
    val weak = ctx.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    return scale == 0f || saver || weak
}

/**
 * سمة Super Controller: ألوان ثابتة للعلامة (بلا Material You)، وبلا ظلال Material (الارتفاع صفر في كل مكان).
 * @param dark سمة داكنة؟ @param navy نمط "ليل كحلي" بدل "أسود خالص". @param highContrast تباين عالٍ (نص ≥ 7:1).
 */
@Composable
fun OzTheme(
    dark: Boolean = isSystemInDarkTheme(),
    navy: Boolean = true,
    highContrast: Boolean = false,
    reducedMotion: Boolean = systemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val base0 = when {
        !dark -> LightOzColors
        navy -> NavyNightOzColors
        else -> PureBlackOzColors
    }
    val c = if (highContrast) base0.highContrast() else base0
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.ink,
        secondary = c.accent, onSecondary = c.onAccent, secondaryContainer = c.accentSoft, onSecondaryContainer = c.ink,
        tertiary = c.info, onTertiary = c.background,
        background = c.background, onBackground = c.ink,
        surface = c.background, onSurface = c.ink, surfaceVariant = c.surface, onSurfaceVariant = c.inkMuted,
        surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, surfaceTint = c.background,
        outline = c.border, outlineVariant = c.divider, error = c.error, onError = c.background,
        inverseSurface = c.ink, inverseOnSurface = c.background, inversePrimary = c.accent,
    )
    CompositionLocalProvider(LocalOzColors provides c, LocalReducedMotion provides reducedMotion) {
        MaterialTheme(colorScheme = scheme, typography = OzTypography, shapes = OzShapes, content = content)
    }
}

/** اختصار للوصول إلى رموز السمة. */
object Oz {
    val colors: OzColors @Composable get() = LocalOzColors.current
    val reducedMotion: Boolean @Composable get() = LocalReducedMotion.current
}
