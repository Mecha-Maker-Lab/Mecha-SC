package com.mmlab.supercontroller.mika

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.R
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.HoloMika
import com.mmlab.supercontroller.designsystem.component.MechaChip
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.armorPlate
import com.mmlab.supercontroller.designsystem.component.filterTouchesWhenObscured
import com.mmlab.supercontroller.designsystem.component.mechaClick
import com.mmlab.supercontroller.designsystem.component.rememberPress
import com.mmlab.supercontroller.designsystem.theme.Depth
import com.mmlab.supercontroller.designsystem.theme.KeyShape
import com.mmlab.supercontroller.designsystem.theme.Motion
import com.mmlab.supercontroller.designsystem.theme.NavyNightOzColors
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.OzTheme
import com.mmlab.supercontroller.designsystem.theme.Palette
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** كيف فُتحت اللوحة: من التطبيق، أو من الفقاعة (يستمع فورًا ويرد بالصوت، والنص عند الحاجة فقط). */
data class MikaEntry(
    val autoListen: Boolean = false,
    val voiceOnly: Boolean = false,
    val quickMessage: Assignment.QuickMessage? = null,
    val run: String? = null,
)

/**
 * لوحة ميكا: يتكوّن من شعاع هولوغرام في أسفل الشاشة فوق خلفية كحلية تتلاشى بلا حافة ولا صندوق،
 * وتبدأ صغيرة ثم تكبر مع الاقتراحات أو لوحة المفاتيح. لا يستمع إلا بطلب المستخدم.
 */
@Composable
fun MikaPanel(
    onDismiss: () -> Unit,
    onStore: () -> Unit,
    onNewAutomation: () -> Unit,
    entry: MikaEntry = MikaEntry(),
    viewModel: MikaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val talk by viewModel.talkLevel.collectAsStateWithLifecycle()
    val hear by viewModel.hearLevel.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sounds = remember { MikaSounds(context) }
    val ear = remember { MikaEar(context, viewModel, sounds::listen) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) ear.listen() else viewModel.failedToHear(HearFailure.NO_PERMISSION)
    }
    val listen: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) ear.listen() else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) {
        viewModel.opened()
        entry.quickMessage?.let { viewModel.confirmQuickMessage(it.targetPackage, it.text) }
        entry.run?.let(viewModel::runNow)
        if (entry.autoListen && entry.quickMessage == null && entry.run == null) listen()
    }
    DisposableEffect(Unit) {
        onDispose {
            ear.release()
            sounds.release()
            viewModel.closed()
        }
    }
    LaunchedEffect(state.openStore, state.openEditor) {
        if (state.openStore) onStore()
        if (state.openEditor) onNewAutomation()
        if (state.openStore || state.openEditor) viewModel.consumedNavigation()
    }
    MikaStage(
        state,
        talk,
        hear,
        entry.voiceOnly,
        MikaStageActions(
            onDismiss = onDismiss,
            onMic = { if (state.listening) ear.stop() else listen() },
            onQuiet = viewModel::quiet,
            onText = viewModel::onText,
            onChip = viewModel::onChip,
            onConfirm = viewModel::confirm,
        ),
    )
}

/** إجراءات المشهد مجمّعة. */
data class MikaStageActions(
    val onDismiss: () -> Unit,
    val onMic: () -> Unit,
    val onQuiet: () -> Unit,
    val onText: (String) -> Unit,
    val onChip: (MikaChip) -> Unit,
    val onConfirm: (Boolean) -> Unit,
)

/** المشهد نفسه بلا ميكروفون ولا خدمات (تستخدمه اللقطات أيضًا). ألوانه كحلية دائمًا مهما كان المظهر. */
@Composable
fun MikaStage(state: MikaUiState, talk: Float, hear: Float, voiceOnly: Boolean, actions: MikaStageActions) {
    val reduced = Oz.reducedMotion
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(if (reduced) 1f else 0f) }
    val dissolve = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(RISE_MS, easing = LinearEasing)) }
    val close: () -> Unit = {
        scope.launch {
            if (!reduced) dissolve.animateTo(1f, tween(DISSOLVE_MS, easing = LinearEasing))
            actions.onDismiss()
        }
    }
    BackHandler(onBack = close)
    val scrim = rise.value * (1f - dissolve.value)
    OzTheme(dark = true, navy = true, reducedMotion = reduced) {
        val c = NavyNightOzColors
        Box(
            Modifier.fillMaxSize().clickable(
                remember {
                    MutableInteractionSource()
                },
                indication = null,
                onClickLabel = stringResource(R.string.mika_close),
                onClick = close,
            ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.28f to c.background.copy(alpha = 0.82f * scrim),
                            1f to c.background.copy(alpha = 0.96f * scrim),
                        ),
                    )
                    // لمس اللوحة نفسها يسكته ولا يغلقها
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = actions.onQuiet)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.screen)
                    .padding(top = Spacing.xxl, bottom = Spacing.md)
                    .animateContentSize(Motion.medium()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                HoloMika(state.face, Modifier.size(FACE.dp), stringResource(R.string.mika_name), rise.value, dissolve.value, talk, hear)
                Column(
                    Modifier.widthIn(max = Spacing.contentMaxWidth).alpha(scrim),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) { Conversation(state, voiceOnly, actions, close) }
            }
        }
    }
}

@Composable
private fun Conversation(state: MikaUiState, voiceOnly: Boolean, actions: MikaStageActions, close: () -> Unit) {
    val c = Oz.colors
    var keyboard by remember { mutableStateOf(false) }
    if (state.heard.isNotBlank()) Text(state.heard, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted, textAlign = TextAlign.Center)
    // من الفقاعة: الصوت يكفي ما لم يحتج المستخدم أن يقرأ أو يختار
    val needsText = !voiceOnly || state.silent || state.confirm != null || state.chips.isNotEmpty() || state.notice != null
    if (needsText && state.reply.isNotBlank()) TypedText(state.reply)
    state.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.holo, textAlign = TextAlign.Center) }
    if (state.confirm != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            PillButton(stringResource(R.string.mika_yes), { actions.onConfirm(true) }, Modifier.filterTouchesWhenObscured())
            PillButton(stringResource(R.string.mika_no), { actions.onConfirm(false) }, filled = false)
        }
    }
    if (state.chips.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) { state.chips.forEach { chip -> MechaChip(selected = false, onClick = { actions.onChip(chip) }, label = { Text(chip.label) }) } }
    }
    if (keyboard) TypeField(actions.onText)
    Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        HoloKey(DsR.drawable.ic_keyboard, stringResource(R.string.mika_keyboard), { keyboard = !keyboard })
        HoloKey(
            DsR.drawable.ic_mic,
            stringResource(if (state.listening) R.string.mika_stop else R.string.mika_listen),
            actions.onMic,
            primary = true,
            lit = state.listening,
        )
        HoloKey(DsR.drawable.ic_close, stringResource(R.string.mika_close), close)
    }
}

/** رد ميكا حرفًا حرفًا مع صوته. قارئ الشاشة يقرأ الجملة كاملة مرة واحدة. */
@Composable
private fun TypedText(text: String) {
    val reduced = Oz.reducedMotion
    var shown by remember(text) { mutableIntStateOf(if (reduced) text.length else 0) }
    LaunchedEffect(text) {
        while (shown < text.length) {
            delay(TYPE_MS)
            shown++
        }
    }
    Text(
        text.take(shown),
        style = MaterialTheme.typography.titleLarge,
        color = Palette.PaperText,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics {
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
        },
    )
}

@Composable
private fun TypeField(onText: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        text,
        { text = it },
        Modifier.fillMaxWidth().focusRequester(focus),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.mika_type)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
            onText(text)
            text = ""
        }),
    )
}

/** زر هولوغرام في اللوحة: الأوسط أكبر، وحافته تضيء أثناء الاستماع. */
@Composable
private fun HoloKey(icon: Int, label: String, onClick: () -> Unit, primary: Boolean = false, lit: Boolean = false) {
    val c = Oz.colors
    val press = rememberPress()
    val glow by animateFloatAsState(if (lit) 1f else 0f, Motion.medium(), label = "micGlow")
    Box(
        Modifier
            .size(if (primary) KEY_BIG.dp else KEY_SMALL.dp)
            .armorPlate(c, if (primary) c.plate else c.surfaceMuted, KeyShape, Depth.key, press.amount)
            .mechaClick(press, KeyShape, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            null,
            Modifier.size(if (primary) 32.dp else 24.dp),
            tint = androidx.compose.ui.graphics.lerp(c.onPlate, c.holo, glow),
        )
    }
}

private const val FACE = 168
private const val KEY_BIG = 72
private const val KEY_SMALL = 52
private const val RISE_MS = 750
private const val DISSOLVE_MS = 420
private const val TYPE_MS = 38L
