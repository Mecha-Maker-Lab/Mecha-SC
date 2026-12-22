// رسم الفيديو التدريبي: مواضع وألوان
@file:Suppress("MagicNumber")

package com.mmlab.mechasm.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.mmlab.mechasm.designsystem.R
import com.mmlab.mechasm.designsystem.theme.Borders
import com.mmlab.mechasm.designsystem.theme.CardShape
import com.mmlab.mechasm.designsystem.theme.Motion
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Palette
import com.mmlab.mechasm.designsystem.theme.Spacing

/** ثلاثة ألوان لكل مشهد: السماء من الأعلى إلى الأسفل، ثم الجبال. */
private val SCENES = listOf(
    Triple(Color(0xFF17366B), Color(0xFFE08A5B), Color(0xFF12203F)),
    Triple(Color(0xFF3B1D5E), Color(0xFFD75A7A), Color(0xFF25103F)),
    Triple(Color(0xFF0E4A57), Color(0xFF8FD3B6), Color(0xFF0A2E38)),
    Triple(Color(0xFF6A2436), Color(0xFFF0B25A), Color(0xFF3E1220)),
)

/**
 * فيديو تدريب مرسوم (ليس فيديو حقيقيًا): ينتقل بـ «التالي» و«السابق»، ويمتلئ القلب بالإعجاب، ويقف بالإيقاف.
 * [description] ما يقوله قارئ الشاشة عن الحالة كلها.
 */
@Composable
fun TrainingFeed(index: Int, liked: Boolean, playing: Boolean, description: String, modifier: Modifier = Modifier) {
    val reduced = Oz.reducedMotion
    Box(modifier.clip(CardShape).border(Borders.thick, Oz.colors.border, CardShape).clearAndSetSemantics { contentDescription = description }) {
        AnimatedContent(
            index,
            transitionSpec = {
                val up = if (targetState >= initialState) 1 else -1
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    slideInVertically(Motion.long()) { it * up } togetherWith slideOutVertically(Motion.long()) { -it * up }
                }
            },
            label = "feed",
        ) { i -> Scene(i, playing && !reduced) }
        Icon(
            painterResource(R.drawable.ic_favorite),
            null,
            Modifier.align(Alignment.CenterEnd).padding(Spacing.md).size(36.dp),
            tint = if (liked) HEART else Color.White.copy(alpha = 0.55f),
        )
        if (!playing) Icon(painterResource(R.drawable.ic_play_pause), null, Modifier.align(Alignment.Center).size(64.dp), tint = Color.White)
    }
}

@Composable
private fun Scene(index: Int, moving: Boolean) {
    val (top, bottom, hills) = SCENES[index % SCENES.size]
    val loop = rememberInfiniteTransition(label = "scene")
    val drift by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(DRIFT_MS, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val t = if (moving) drift else 0.5f
            drawRect(Brush.verticalGradient(listOf(top, bottom)))
            drawCircle(Palette.MikaYellow, size.minDimension * 0.11f, Offset(size.width * (0.3f + 0.2f * t), size.height * 0.34f))
            hill(hills.copy(alpha = 0.6f), 0.62f, 0.1f * t)
            hill(hills, 0.76f, -0.08f * t)
        }
        Text(
            (index + 1).toString(),
            Modifier.align(Alignment.BottomStart).padding(Spacing.md),
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
        )
    }
}

private fun DrawScope.hill(color: Color, base: Float, shift: Float) {
    val w = size.width
    val h = size.height
    drawPath(
        Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * base)
            lineTo(w * (0.25f + shift), h * (base - 0.14f))
            lineTo(w * (0.5f + shift), h * (base + 0.04f))
            lineTo(w * (0.78f + shift), h * (base - 0.1f))
            lineTo(w, h * base)
            lineTo(w, h)
            close()
        },
        color,
    )
}

private val HEART = Color(0xFFFF4D6A)
private const val DRIFT_MS = 4000
