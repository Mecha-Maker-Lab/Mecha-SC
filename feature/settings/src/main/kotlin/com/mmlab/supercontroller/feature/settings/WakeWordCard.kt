package com.mmlab.supercontroller.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.WakeWordMode
import com.mmlab.supercontroller.core.domain.wake.EnrollResult
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/**
 * كلمة التنبيه «ميكا»: متى نستمع، وتسجيل صوت المستخدم ثلاث مرات.
 * إذن الميكروفون يُطلب بعد إفصاح واضح وعند الضغط على «سجّل» فقط.
 */
@Composable
internal fun WakeWordCard(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    val wake = state.wake
    var disclosure by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        if (ok) onEvent(SettingsEvent.RecordWake)
    }
    val record = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) onEvent(SettingsEvent.RecordWake) else disclosure = true
    }

    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.st_wake_title), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Text(stringResource(R.string.st_wake_sub), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
        ChoiceGroup(
            stringResource(R.string.st_wake_when),
            listOf(
                WakeWordMode.OFF to stringResource(R.string.st_wake_off),
                WakeWordMode.ALWAYS to stringResource(R.string.st_wake_always),
                WakeWordMode.CHARGING to stringResource(R.string.st_wake_charging),
                WakeWordMode.CAR to stringResource(R.string.st_wake_car),
            ),
            state.settings.wakeWord,
        ) { onEvent(SettingsEvent.Change(SettingsChange.WakeWord(it))) }

        val status = when {
            wake.recording -> stringResource(R.string.st_wake_listening)
            wake.last == EnrollResult.NO_SPEECH -> stringResource(R.string.st_wake_no_speech)
            wake.last == EnrollResult.INCONSISTENT -> stringResource(R.string.st_wake_inconsistent)
            denied || wake.last == EnrollResult.NO_PERMISSION -> stringResource(R.string.st_wake_denied)
            wake.samples >= SAMPLES -> stringResource(R.string.st_wake_ready)
            else -> stringResource(R.string.st_wake_progress, wake.samples, SAMPLES)
        }
        Text(
            status,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (wake.last == EnrollResult.OK || wake.samples >= SAMPLES) c.ink else c.inkMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val label = if (wake.samples >= SAMPLES) R.string.st_wake_record_again else R.string.st_wake_record
            PillButton(stringResource(label), { if (!wake.recording) record() })
            if (wake.samples > 0) PillButton(stringResource(R.string.st_wake_delete), { onEvent(SettingsEvent.ClearWake) }, filled = false)
        }
    }

    // الإفصاح الواضح قبل نافذة النظام (سياسة Play للميكروفون)
    if (disclosure) {
        AlertDialog(
            onDismissRequest = { disclosure = false },
            title = { Text(stringResource(R.string.st_wake_title)) },
            text = { Text(stringResource(R.string.st_wake_disclosure)) },
            confirmButton = {
                TextButton({
                    disclosure = false
                    request.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text(stringResource(R.string.st_wake_continue)) }
            },
            dismissButton = { TextButton({ disclosure = false }) { Text(stringResource(R.string.st_wake_not_now)) } },
        )
    }
}

private const val SAMPLES = 3
