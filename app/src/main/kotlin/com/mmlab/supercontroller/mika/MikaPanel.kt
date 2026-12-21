package com.mmlab.supercontroller.mika

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MikaFace
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.filterTouchesWhenObscured
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import java.util.Locale

/**
 * لوحة ميكا بنصف ارتفاع الشاشة فوق أي تبويب. الكلام يُفهم على الجهاز (التعرّف المحلي حين يتوفر)،
 * والكتابة متاحة دائمًا. لا كلمة تنبيه: ميكا يستمع فقط حين تضغط زره.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikaPanel(
    onDismiss: () -> Unit,
    onStore: () -> Unit,
    onNewAutomation: () -> Unit,
    quickMessage: Assignment.QuickMessage? = null,
    viewModel: MikaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(quickMessage) { quickMessage?.let { viewModel.confirmQuickMessage(it.targetPackage, it.text) } }
    val context = LocalContext.current
    val c = Oz.colors
    var text by remember { mutableStateOf("") }
    val ear = remember { MikaEar(context, viewModel) }
    DisposableEffect(Unit) { onDispose { ear.release() } }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) ear.listen() }
    LaunchedEffect(state.openStore, state.openEditor) {
        if (state.openStore) onStore()
        if (state.openEditor) onNewAutomation()
        if (state.openStore || state.openEditor) viewModel.consumedNavigation()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(HALF).navigationBarsPadding().padding(horizontal = Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            MikaFace(state.face, Modifier.size(FACE.dp), stringResource(R.string.mika_name))
            if (state.heard.isNotBlank()) Text("«${state.heard}»", style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
            Text(
                state.reply.ifBlank { stringResource(R.string.mika_hint) },
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (state.confirm != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    PillButton(stringResource(R.string.mika_yes), { viewModel.confirm(true) }, Modifier.filterTouchesWhenObscured())
                    PillButton(stringResource(R.string.mika_no), { viewModel.confirm(false) }, filled = false)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                state.chips.forEach { chip -> SuggestionChip(onClick = { viewModel.onChip(chip) }, label = { Text(chip.label) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    text,
                    { text = it },
                    Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.mika_type)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        viewModel.onText(text)
                        text = ""
                    }),
                )
                FilledIconButton(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        ear.listen()
                    } else {
                        mic.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }, Modifier.size(Spacing.touch)) {
                    Icon(painterResource(DsR.drawable.ic_mic), stringResource(R.string.mika_listen))
                }
            }
        }
    }
}

/** أذن ميكا: التعرّف على الكلام على الجهاز (Android 12+) أو المفضَّل دون اتصال. */
private class MikaEar(private val context: Context, private val vm: MikaViewModel) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null

    fun listen() {
        val r = recognizer ?: create()?.also { recognizer = it } ?: return vm.failedToHear()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        vm.listening(true)
        r.startListening(intent)
    }

    private fun create(): SpeechRecognizer? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(
            context,
        ) -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)

        SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)

        else -> null
    }?.also { it.setRecognitionListener(this) }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    override fun onResults(results: Bundle?) {
        vm.listening(false)
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (text.isNullOrBlank()) vm.failedToHear() else vm.onText(text)
    }

    override fun onError(error: Int) {
        vm.listening(false)
        vm.failedToHear()
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}

private const val HALF = 0.5f
private const val FACE = 120
