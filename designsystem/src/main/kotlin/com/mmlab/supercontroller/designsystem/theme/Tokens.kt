package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** المسافات: وحدة 8dp، هامش الشاشة 16dp، وأهداف لمس ≥ 48dp. Super Controller أداة: كثافة أعلى قليلًا. */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    val screen = 16.dp
    val touch = 48.dp
    val bannerGap = 8.dp
    val contentMaxWidth = 720.dp
}

/** سماكات الحدود: 2dp للبطاقات والأزرار والحقول والحوارات، 1dp للفواصل والعناصر الصغيرة. */
object Borders {
    val thick = 2.dp
    val thin = 1.dp
}

/** الظل الوحيد المسموح: نسخة صلبة بلا تمويه، 4dp للأسفل و4dp نحو جهة النهاية. */
object HardShadow {
    val offset = 4.dp
}

/** البرغي: قطر 4dp، يبعد 8dp عن الزاوية. */
object Rivet {
    val diameter = 4.dp
    val inset = 8.dp
}

/** أنصاف الأقطار: البطاقات والحوارات 8dp، الحقول 6dp، الأزرار كبسولة. */
object Radii {
    val card = 8.dp
    val field = 6.dp
}

val OzShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.field),
    small = RoundedCornerShape(Radii.field),
    medium = RoundedCornerShape(Radii.card),
    large = RoundedCornerShape(Radii.card),
    extraLarge = RoundedCornerShape(Radii.card),
)

val PillShape = CircleShape

/** الحركة الميكانيكية: 140 / 220 / 420 مللي ثانية بمنحنى OutCubic، ونابض "استقرار" صغير. */
object Motion {
    const val SHORT = 140
    const val MEDIUM = 220
    const val LONG = 420
    const val SPLASH_TOTAL = 3500
    const val WELCOME_TOTAL = 4000
    const val LOADER_DELAY = 300L
    val OutCubic: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
    fun <T> short() = tween<T>(SHORT, easing = OutCubic)
    fun <T> medium() = tween<T>(MEDIUM, easing = OutCubic)
    fun <T> long() = tween<T>(LONG, easing = OutCubic)
    fun <T> settle() = spring<T>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
}

/** هل أوقف المستخدم الحركة (إعداد النظام) أو فُعّل توفير البطارية؟ */
val LocalReducedMotion = compositionLocalOf { false }
