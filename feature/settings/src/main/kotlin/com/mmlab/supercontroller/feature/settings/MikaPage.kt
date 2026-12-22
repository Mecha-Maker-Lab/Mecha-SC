package com.mmlab.supercontroller.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.voice.VoicePicker
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaSlider
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** كل ما يخص ميكا: اسم المستخدم، الصوت، الفقاعة، وطرق ندائه. */
@Composable
internal fun MikaPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, actions: SettingsActions, nav: SettingsNav) {
    val s = state.settings
    val change = { c: SettingsChange -> onEvent(SettingsEvent.Change(c)) }
    PillButton(stringResource(R.string.st_mika_talk), nav.onMika, Modifier.fillMaxWidth(), icon = DsR.drawable.ic_mic)
    RivetedCard(Modifier.fillMaxWidth()) { NameField(s.userName) { change(SettingsChange.UserName(it)) } }
    SectionTitle(stringResource(R.string.st_voice))
    RivetedCard(Modifier.fillMaxWidth()) { VoiceCard(s, change, actions) }
    SectionTitle(stringResource(R.string.st_mika_bubble))
    RivetedCard(Modifier.fillMaxWidth()) {
        SwitchRow(
            stringResource(R.string.st_mika_bubble),
            s.mikaBubble,
            { on ->
                change(SettingsChange.MikaBubble(on))
                if (on && !actions.bubbleReady()) actions.overlaySettings()
            },
            subtitle = stringResource(R.string.st_mika_bubble_sub),
        )
        if (s.mikaBubble) BubbleSizeSlider(s.bubbleSize) { change(SettingsChange.BubbleSize(it)) }
    }
    SectionTitle(stringResource(R.string.st_mika_call))
    LinkItem(DsR.drawable.ic_info, stringResource(R.string.st_mika_assistant), actions::assistantSettings)
    WakeWordCard(state, onEvent)
}

@Composable
private fun NameField(saved: String, onChange: (String) -> Unit) {
    var text by remember { mutableStateOf<String?>(null) }
    // نحفظ بعد توقف الكتابة بقليل بدل كل حرف
    LaunchedEffect(text) {
        val t = text ?: return@LaunchedEffect
        delay(SAVE_DELAY)
        onChange(t.trim())
    }
    OutlinedTextField(
        text ?: saved,
        { text = it.take(NAME_LIMIT) },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.st_user_name)) },
        supportingText = { Text(stringResource(R.string.st_user_name_sub)) },
    )
}

@Composable
private fun VoiceCard(s: Settings, change: (SettingsChange) -> Unit, actions: SettingsActions) {
    val scope = rememberCoroutineScope()
    val voices by produceState<List<String>?>(null, actions) { value = actions.mikaVoices() }
    val list = voices ?: return Text(stringResource(R.string.st_voice_loading), color = Oz.colors.inkMuted)
    if (list.isEmpty()) {
        Text(stringResource(R.string.st_voice_missing), style = MaterialTheme.typography.bodyMedium, color = Oz.colors.warning)
    } else {
        val male = stringResource(R.string.st_voice_male)
        Dropdown(
            stringResource(R.string.st_voice_pick),
            listOf<Pair<String?, String>>(null to stringResource(R.string.st_voice_auto)) +
                list.mapIndexed { i, v -> v to latinString(R.string.st_voice_number, i + 1) + if (VoicePicker.isMale(v)) " · $male" else "" },
            s.mikaVoice?.takeIf { it in list },
        ) { change(SettingsChange.MikaVoice(it)) }
    }
    Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (list.isNotEmpty()) PillButton(stringResource(R.string.st_voice_try), { scope.launch { actions.tryVoice() } }, icon = DsR.drawable.ic_volume)
        PillButton(stringResource(R.string.st_voice_more), actions::voiceSettings, filled = list.isEmpty(), icon = DsR.drawable.ic_open_in_new)
    }
}

@Composable
private fun BubbleSizeSlider(size: Int, onChange: (Int) -> Unit) {
    var value by remember(size) { mutableFloatStateOf(size.toFloat()) }
    Text(stringResource(R.string.st_bubble_size), style = MaterialTheme.typography.bodyLarge, color = Oz.colors.ink)
    MechaSlider(value, { value = it }, onDone = { onChange(value.toInt()) }, range = Settings.BUBBLE_MIN.toFloat()..Settings.BUBBLE_MAX.toFloat())
}

private const val SAVE_DELAY = 600L
private const val NAME_LIMIT = 24
