package com.mmlab.supercontroller.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CutCornerShape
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
    val focus = 3.dp
}

/** البرغي: قطر 6dp، يبعد 11dp عن الزاوية، في الزاويتين غير المقطوعتين. */
object Rivet {
    val diameter = 6.dp
    val inset = 11.dp
}

/** سماكة اللوح: حافة سفلية داكنة تعطيه وزنًا، والزر أسمك كي ينضغط بعمق. */
object Depth {
    val plate = 3.dp
    val key = 5.dp
}

/** قطع الزوايا بدل التدوير: زاوية البداية السفلى وزاوية النهاية العليا (تنعكس في RTL). */
object Radii {
    val card = 16.dp
    val field = 8.dp
    val key = 10.dp
}

val CardShape = CutCornerShape(topEnd = Radii.card, bottomStart = Radii.card)
val FieldShape = CutCornerShape(topEnd = Radii.field, bottomStart = Radii.field)
val KeyShape = CutCornerShape(topEnd = Radii.key, bottomStart = Radii.key)

val OzShapes = Shapes(
    extraSmall = FieldShape,
    small = FieldShape,
    medium = CardShape,
    large = CardShape,
    extraLarge = CardShape,
)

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
