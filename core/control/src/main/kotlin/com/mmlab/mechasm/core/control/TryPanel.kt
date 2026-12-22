package com.mmlab.mechasm.core.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.designsystem.component.TrainingFeed
import com.mmlab.mechasm.designsystem.format.latinString
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Spacing

/** اسم الزر للعرض. */
@Composable
fun keyLabel(key: String): String = Labels.key(key)?.let { stringResource(it) } ?: Labels.rawKey(key)

/** فيديو التدريب وتحته ما يفعله المستخدم الآن، ثم ما وصل من زره وعمله. */
@Composable
fun TryPanel(method: ControlMethod, state: TryState, feed: Modifier) {
    val c = Oz.colors
    val last = state.last
    val text = if (last == null) {
        stringResource(waiting(method))
    } else {
        val done = stringResource(Labels.command(last.command))
        last.input?.let { "${keyLabel(it.key)} · ${stringResource(Labels.press(it.press))}: $done" } ?: done
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        TrainingFeed(state.index, state.liked, state.playing, latinString(R.string.try_feed, state.index + 1), feed)
        Text(
            text,
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium,
            color = if (last == null) c.ink else c.success,
            textAlign = TextAlign.Center,
        )
    }
}

private fun waiting(m: ControlMethod): Int = when (m) {
    ControlMethod.VOLUME_BUTTONS -> R.string.try_volume
    ControlMethod.BLUETOOTH -> R.string.try_bluetooth
    ControlMethod.AUTO_SCROLL -> R.string.try_auto_scroll
    ControlMethod.VOICE -> R.string.try_voice
}
