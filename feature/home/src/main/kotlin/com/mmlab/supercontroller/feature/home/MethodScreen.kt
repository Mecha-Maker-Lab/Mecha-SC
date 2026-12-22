package com.mmlab.supercontroller.feature.home

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.domain.control.Assignment
import com.mmlab.supercontroller.core.domain.control.BindingKey
import com.mmlab.supercontroller.core.domain.control.Command
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.control.GlobalAction
import com.mmlab.supercontroller.core.domain.control.MotionKeys
import com.mmlab.supercontroller.designsystem.component.MechaRadio
import com.mmlab.supercontroller.designsystem.component.MechaSlider
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.PlainItem
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.SwitchRow
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import com.mmlab.supercontroller.designsystem.theme.TechValueStyle

@Composable
fun MethodRoute(onBack: () -> Unit, viewModel: MethodViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MethodScreen(state, viewModel::onEvent, onBack)
}

/** اسم مقروء للزر: رموز المفاتيح تُعرض باسمها في Android، وحركات الهاتف باسمها الثابت. */
fun keyName(key: String): String = key.toIntOrNull()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") } ?: key

/** اسم المُدخل للعرض: الحركات بأسماء مترجمة، والأزرار باسم مفتاحها. */
@Composable
fun inputName(key: String): String = MOTION_NAMES[key]?.let { stringResource(it) } ?: keyName(key)

private val MOTION_NAMES = mapOf(
    MotionKeys.TILT_FORWARD to R.string.mk_tilt_forward,
    MotionKeys.TILT_BACK to R.string.mk_tilt_back,
    MotionKeys.SHAKE to R.string.mk_shake,
    MotionKeys.FLIP to R.string.mk_flip,
    MotionKeys.NOD_DOWN to R.string.mk_nod_down,
    MotionKeys.NOD_UP to R.string.mk_nod_up,
    MotionKeys.TURN_LEFT to R.string.mk_turn_left,
    MotionKeys.TURN_RIGHT to R.string.mk_turn_right,
    MotionKeys.LONG_BLINK to R.string.mk_long_blink,
)

@Composable
fun MethodScreen(state: MethodUiState, onEvent: (MethodEvent) -> Unit, onBack: () -> Unit) {
    val c = Oz.colors
    var editing by remember { mutableStateOf<BindingKey?>(null) }
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(Labels.method(state.method)), onBack = onBack, backLabel = stringResource(R.string.back))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                RivetedCard(Modifier.fillMaxWidth()) {
                    SwitchRow(stringResource(R.string.method_enable), state.enabled, { onEvent(MethodEvent.SetEnabled(it)) })
                    Text(stringResource(Labels.methodHelp(state.method)), style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                }
                // الشرح الخاص بكل طريقة
                SectionTitle(stringResource(R.string.method_tutorial))
                RivetedCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(tutorial(state.method)), style = MaterialTheme.typography.bodyLarge, color = c.ink)
                }
                when (state.method) {
                    ControlMethod.AUTO_SCROLL -> AutoScrollCard(state, onEvent)

                    ControlMethod.VOICE -> Unit

                    else -> {
                        if (state.method == ControlMethod.HEAD_EYE) HeadEyeCard(state, onEvent)
                        TestCard(state, onEvent)
                        SectionTitle(stringResource(R.string.method_mapping))
                        RivetedCard(Modifier.fillMaxWidth()) {
                            state.bindings.forEach { (key, a) ->
                                PlainItem(Modifier.fillMaxWidth(), onClick = { editing = key }) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${inputName(key.key)} · ${stringResource(Labels.press(key.press))}", style = TechValueStyle, color = c.ink)
                                        Text(stringResource(Labels.assignmentKind(a)), color = c.accent)
                                    }
                                }
                            }
                            PillButton(stringResource(R.string.method_reset), {
                                onEvent(MethodEvent.Reset)
                            }, Modifier.padding(top = Spacing.sm), filled = false)
                        }
                    }
                }
            }
        }
    }
    val target = editing ?: state.learning
    if (target != null) {
        AssignDialog(target, onPick = {
            onEvent(MethodEvent.Assign(target, it))
            editing = null
        }, onDismiss = {
            editing = null
            onEvent(MethodEvent.CancelLearn)
        })
    }
}

private fun tutorial(m: ControlMethod): Int = when (m) {
    ControlMethod.BLUETOOTH_MEDIA -> R.string.mt_bt_media
    ControlMethod.BLUETOOTH_KEYS -> R.string.mt_bt_keys
    ControlMethod.VOLUME_BUTTONS -> R.string.mt_volume
    ControlMethod.VOICE -> R.string.mt_voice
    ControlMethod.MOTION -> R.string.mt_motion
    ControlMethod.HEAD_EYE -> R.string.mt_head_eye
    ControlMethod.AUTO_SCROLL -> R.string.mt_auto_scroll
}

/** منطقة الاختبار ووضع التعلّم: اضغط زرًا، فيظهر اسمه وعمله الحالي، ثم «اربط هذا الزر». */
@Composable
private fun TestCard(state: MethodUiState, onEvent: (MethodEvent) -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.method_test), style = MaterialTheme.typography.titleMedium, color = c.ink)
        if (state.testing) {
            Column(Modifier.padding(vertical = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite }) {
                val last = state.lastTest
                if (last == null) {
                    Text(stringResource(R.string.method_test_waiting), color = c.inkMuted)
                } else {
                    Text("${inputName(last.input.key)} · ${stringResource(Labels.press(last.input.press))}", style = TechValueStyle, color = c.ink)
                    Text(stringResource(Labels.assignmentKind(last.assignment)), color = c.accent, style = MaterialTheme.typography.titleMedium)
                    PillButton(stringResource(R.string.method_learn), { onEvent(MethodEvent.Learn) }, Modifier.padding(top = Spacing.sm))
                }
            }
        }
        PillButton(
            stringResource(if (state.testing) R.string.method_test_stop else R.string.method_test_start),
            { onEvent(MethodEvent.SetTesting(!state.testing)) },
            Modifier.padding(top = Spacing.sm),
            filled = !state.testing,
        )
    }
}

@Composable
private fun AutoScrollCard(state: MethodUiState, onEvent: (MethodEvent) -> Unit) {
    val c = Oz.colors
    RivetedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.selectableGroup()) {
            listOf(true to R.string.as_after_end, false to R.string.as_timer).forEach { (afterEnd, label) ->
                Row(
                    Modifier.fillMaxWidth().selectable(
                        selected = state.autoScrollAfterEnd == afterEnd,
                        role = Role.RadioButton,
                        onClick = { onEvent(MethodEvent.AutoScroll(afterEnd, state.autoScrollSeconds)) },
                    ).padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MechaRadio(state.autoScrollAfterEnd == afterEnd)
                    Text(stringResource(label), Modifier.padding(start = Spacing.sm), color = c.ink)
                }
            }
        }
        Text(latinString(R.string.as_seconds, state.autoScrollSeconds), color = c.ink, modifier = Modifier.padding(top = Spacing.sm))
        MechaSlider(
            value = state.autoScrollSeconds.toFloat(),
            onValueChange = { onEvent(MethodEvent.AutoScroll(state.autoScrollAfterEnd, it.toInt())) },
            range = 3f..120f,
        )
        Text(stringResource(R.string.as_fallback), style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
    }
}

/** اختيار عمل الزر: أوامر التحكم، أو ميكا، أو إجراءات النظام، أو بلا عمل. */
@Composable
private fun AssignDialog(key: BindingKey, onPick: (Assignment?) -> Unit, onDismiss: () -> Unit) {
    val options: List<Assignment?> = Command.entries.map { Assignment.Control(it) } +
        listOf(Assignment.StartMika) + GlobalAction.entries.map { Assignment.System(it) } + listOf(null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${inputName(key.key)} · ${stringResource(Labels.press(key.press))}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { a ->
                    PlainItem(Modifier.fillMaxWidth(), onClick = { onPick(a) }) {
                        Text(stringResource(Labels.assignmentKind(a)), color = Oz.colors.ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
