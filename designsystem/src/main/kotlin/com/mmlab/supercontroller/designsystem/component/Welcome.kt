package com.mmlab.supercontroller.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlinx.coroutines.delay

/**
 * شاشة ترحيب Oz: تظهر مرة واحدة عند أول تشغيل فقط. Oz يلوّح ويقدّم التطبيق فوق خلفية النمط،
 * مدتها 4 ثوانٍ، ونقرة في أي وقت تتخطاها. بلا محتوى تعليمي.
 */
@Composable
fun OzWelcomeScreen(title: String, subtitle: String, skipLabel: String, robotDescription: String, onDone: () -> Unit) {
    val c = Oz.colors
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(Unit) {
        delay(Motion.WELCOME_TOTAL.toLong())
        done()
    }
    val reduced = Oz.reducedMotion
    val wave by rememberInfiniteTransition(label = "wave").animateFloat(
        0f,
        if (reduced) 0f else 14f,
        infiniteRepeatable(tween(Motion.LONG, easing = LinearEasing), RepeatMode.Reverse),
        label = "waveArm",
    )
    PatternBackground(
        Modifier.fillMaxSize().background(c.background)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = skipLabel, role = Role.Button) { done() },
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OzRobot(OzMood.WAVING, Modifier.size(width = 200.dp, height = 240.dp), description = robotDescription, wave = wave)
            Spacer(Modifier.height(Spacing.lg))
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = c.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    heading()
                },
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = c.inkMuted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Spacing.xl))
            Text(skipLabel, style = MaterialTheme.typography.labelMedium, color = c.inkMuted)
        }
    }
}
