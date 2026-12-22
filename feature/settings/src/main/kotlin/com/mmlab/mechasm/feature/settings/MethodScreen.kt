package com.mmlab.mechasm.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.mechasm.core.control.Labels
import com.mmlab.mechasm.core.control.TryPanel
import com.mmlab.mechasm.core.control.keyLabel
import com.mmlab.mechasm.core.domain.control.BindingKey
import com.mmlab.mechasm.core.domain.control.Command
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.control.PressType
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.voice.EnrollResult
import com.mmlab.mechasm.core.domain.voice.VoiceCommands
import com.mmlab.mechasm.core.domain.voice.WordMatcher
import com.mmlab.mechasm.designsystem.R as DsR
import com.mmlab.mechasm.designsystem.component.Chevron
import com.mmlab.mechasm.designsystem.component.MechaSlider
import com.mmlab.mechasm.designsystem.component.OzTopBar
import com.mmlab.mechasm.designsystem.component.PillButton
import com.mmlab.mechasm.designsystem.component.PlainItem
import com.mmlab.mechasm.designsystem.component.PlateCard
import com.mmlab.mechasm.designsystem.component.PowerLed
import com.mmlab.mechasm.designsystem.component.SectionTitle
import com.mmlab.mechasm.designsystem.component.SwitchRow
import com.mmlab.mechasm.designsystem.format.latinString
import com.mmlab.mechasm.designsystem.theme.Oz
import com.mmlab.mechasm.designsystem.theme.Spacing

@Composable
fun MethodRoute(onBack: () -> Unit, viewModel: MethodViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(state.enabled) {
        if (state.enabled) viewModel.onEvent(MethodEvent.Trying(true))
        onPauseOrDispose { viewModel.onEvent(MethodEvent.Trying(false)) }
    }
    MethodScreen(state, viewModel::onEvent, onBack)
}

/** ما يُغيَّر في نافذة الاختيار: ضغطة على كل الأزرار، أو زر واحد بعينه. */
private sealed interface Target {
    data class Press(val press: PressType) : Target
    data class Key(val key: BindingKey) : Target
}

@Composable
fun MethodScreen(state: MethodUiState, onEvent: (MethodEvent) -> Unit, onBack: () -> Unit) {
    val c = Oz.colors
    var target by remember { mutableStateOf<Target?>(null) }
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(Labels.method(state.method)), onBack = onBack, backLabel = stringResource(R.string.st_back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PlateCard(Modifier.fillMaxWidth()) {
                    SwitchRow(stringResource(R.string.mt_enable), state.enabled, { onEvent(MethodEvent.SetEnabled(it)) })
                    Text(stringResource(tutorial(state.method)), style = MaterialTheme.typography.bodyLarge, color = c.inkMuted)
                }
                if (!state.enabled) return@Column
                if (state.method == ControlMethod.VOICE) VoiceCard(state.voice, onEvent)
                if (state.method == ControlMethod.AUTO_SCROLL) ScrollCard(state.autoScrollSeconds) { onEvent(MethodEvent.AutoScroll(it)) }
                if (state.presses.isNotEmpty()) PressesCard(state, onReset = { onEvent(MethodEvent.Reset) }) { target = it }
                SectionTitle(stringResource(R.string.mt_try))
                TryPanel(state.method, state.feed, Modifier.fillMaxWidth().height(FEED))
                // زر بعينه: يضغطه المستخدم في التجربة ثم يغيّر عمله وحده
                state.feed.last?.input?.let { input ->
                    PillButton(
                        stringResource(R.string.mt_change_key),
                        { target = Target.Key(BindingKey(input.method, input.key, input.press)) },
                        Modifier.fillMaxWidth(),
                        filled = false,
                    )
                }
            }
        }
    }
    target?.let { t ->
        CommandDialog(titleOf(t), onDismiss = { target = null }) { command ->
            target = null
            when (t) {
                is Target.Press -> onEvent(MethodEvent.AssignPress(t.press, command))
                is Target.Key -> onEvent(MethodEvent.AssignKey(t.key, command))
            }
        }
    }
}

@Composable
private fun titleOf(t: Target): String = when (t) {
    is Target.Press -> stringResource(Labels.press(t.press))
    is Target.Key -> "${keyLabel(t.key.key)} · ${stringResource(Labels.press(t.key.press))}"
}

private fun tutorial(m: ControlMethod): Int = when (m) {
    ControlMethod.VOLUME_BUTTONS -> R.string.mt_volume
    ControlMethod.BLUETOOTH -> R.string.mt_bluetooth
    ControlMethod.AUTO_SCROLL -> R.string.mt_auto_scroll
    ControlMethod.VOICE -> R.string.mt_voice
}

/** أربعة أسطر فقط: كل ضغطة وعملها، وتشمل كل أزرار الطريقة. ثم الأزرار التي خصّصها المستخدم إن وُجدت. */
@Composable
private fun PressesCard(state: MethodUiState, onReset: () -> Unit, onPick: (Target) -> Unit) {
    SectionTitle(stringResource(R.string.mt_presses))
    state.presses.forEach { (press, command) -> ActionRow(stringResource(Labels.press(press)), command) { onPick(Target.Press(press)) } }
    if (state.custom.isNotEmpty()) SectionTitle(stringResource(R.string.mt_custom))
    state.custom.forEach { (key, command) -> ActionRow(titleOf(Target.Key(key)), command) { onPick(Target.Key(key)) } }
    PillButton(stringResource(R.string.mt_reset), onReset, filled = false, icon = DsR.drawable.ic_refresh)
}

@Composable
private fun ActionRow(title: String, command: Command?, onClick: () -> Unit) {
    val c = Oz.colors
    PlainItem(Modifier.fillMaxWidth(), onClick = onClick) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = c.inkMuted)
        Text(stringResource(Labels.command(command)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = c.ink)
        Chevron()
    }
}

@Composable
private fun ScrollCard(seconds: Int, onChange: (Int) -> Unit) {
    // نحفظ عند رفع الإصبع فقط
    var shown by remember(seconds) { mutableIntStateOf(seconds) }
    PlateCard(Modifier.fillMaxWidth()) {
        Text(latinString(R.string.mt_every_seconds, shown), style = MaterialTheme.typography.titleLarge, color = Oz.colors.ink)
        MechaSlider(
            shown.toFloat(),
            { shown = it.toInt() },
            range = Settings.AUTO_SCROLL_MIN.toFloat()..Settings.AUTO_SCROLL_MAX.toFloat(),
            onDone = { onChange(shown) },
        )
    }
}

/** تعليم الكلمات: يقول المستخدم كلمته لكل أمر ثلاث مرات. إذن الميكروفون يُطلب بعد الإفصاح. */
@Composable
private fun VoiceCard(voice: VoiceUi, onEvent: (MethodEvent) -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Command?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // المرفوض نهائيًا لا يُسأل عنه مرة أخرى: نتيجة التسجيل تقول ذلك وتعرض زر الإعدادات
        pending?.let { onEvent(MethodEvent.Record(it)) }
        if (granted) pending = null
    }
    val record = { command: Command ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onEvent(MethodEvent.Record(command))
        } else {
            pending = command
        }
    }
    PlateCard(Modifier.fillMaxWidth()) {
        VoiceCommands.forEach { command ->
            val n = voice.samples[command] ?: 0
            val done = n >= WordMatcher.MIN_TEMPLATES
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Labels.command(command)), style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        repeat(WordMatcher.MIN_TEMPLATES) { PowerLed(it < n) }
                        Text(latinString(R.string.vc_count, n, WordMatcher.MIN_TEMPLATES), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                    }
                }
                if (n > 0) {
                    IconButton({ onEvent(MethodEvent.Forget(command)) }, enabled = voice.recording == null) {
                        Icon(painterResource(DsR.drawable.ic_delete), stringResource(R.string.vc_delete), tint = c.inkMuted)
                    }
                }
                val label = when {
                    voice.recording == command -> R.string.vc_listening
                    done -> R.string.vc_again
                    else -> R.string.vc_record
                }
                PillButton(stringResource(label), { record(command) }, enabled = voice.recording == null, filled = !done)
            }
        }
        val message = when (voice.last) {
            EnrollResult.NO_SPEECH -> R.string.vc_no_speech
            EnrollResult.INCONSISTENT -> R.string.vc_inconsistent
            EnrollResult.NO_PERMISSION -> R.string.vc_denied
            EnrollResult.OK, null -> null
        }
        if (message != null) {
            Text(
                stringResource(message),
                Modifier.padding(top = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = c.warning,
            )
        }
        if (voice.last == EnrollResult.NO_PERMISSION) {
            PillButton(stringResource(R.string.vc_open_settings), {
                context.startActivity(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            }, Modifier.padding(top = Spacing.sm), filled = false)
        }
    }
    if (pending != null && voice.recording == null && voice.last != EnrollResult.NO_PERMISSION) {
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.vc_disclosure_title)) },
            text = { Text(stringResource(R.string.vc_disclosure)) },
            confirmButton = { TextButton({ ask.launch(Manifest.permission.RECORD_AUDIO) }) { Text(stringResource(R.string.vc_continue)) } },
            dismissButton = { TextButton({ pending = null }) { Text(stringResource(R.string.st_cancel)) } },
        )
    }
}

/** اختيار العمل من الأوامر كلها، أو «بلا عمل». */
@Composable
private fun CommandDialog(title: String, onDismiss: () -> Unit, onPick: (Command?) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            (Command.entries + null).forEach { command ->
                PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(command) }) {
                    Text(stringResource(Labels.command(command)), style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) } },
)

private val FEED = 260.dp
