package com.mmlab.supercontroller.feature.automations

import android.content.Intent
import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.RunOutcome
import com.mmlab.supercontroller.core.domain.automation.Templates
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaSwitch
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.format.latinDigits
import com.mmlab.supercontroller.designsystem.format.latinString
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing
import kotlinx.coroutines.launch

/** إجراءات تخرج من القسم: فتح المحرر (null = جديدة). */
data class AutomationsNav(val onEdit: (String?) -> Unit, val onStore: () -> Unit)

@Composable
fun AutomationsRoute(nav: AutomationsNav, viewModel: AutomationsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current
    val res = context.resources
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { m ->
            when (m) {
                is AutomationsMessage.Deleted -> {
                    val r = snack.showSnackbar(res.getString(R.string.au_deleted), res.getString(R.string.au_undo), duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) viewModel.onEvent(AutomationsEvent.Undo(m.id))
                }

                is AutomationsMessage.Ran -> snack.showSnackbar(
                    res.getString(
                        when (m.outcome) {
                            RunOutcome.SUCCESS -> R.string.au_ran_ok
                            RunOutcome.SKIPPED -> R.string.au_ran_skipped
                            else -> R.string.au_ran_failed
                        },
                    ),
                )

                is AutomationsMessage.Imported -> snack.showSnackbar(res.getString(R.string.au_imported, m.count).latinDigits())

                AutomationsMessage.ImportInvalid -> snack.showSnackbar(res.getString(R.string.au_import_invalid))

                AutomationsMessage.ImportNeedsUpdate -> snack.showSnackbar(res.getString(R.string.au_import_update))

                AutomationsMessage.NoSlots -> {
                    val r = snack.showSnackbar(res.getString(R.string.au_no_slots), res.getString(R.string.au_get_more))
                    if (r == SnackbarResult.ActionPerformed) nav.onStore()
                }

                is AutomationsMessage.Created -> nav.onEdit(m.id)
            }
        }
    }
    AutomationsScreen(state, viewModel::onEvent, nav, viewModel::exportText, snack)
}

@Composable
fun AutomationsScreen(
    state: AutomationsUiState,
    onEvent: (AutomationsEvent) -> Unit,
    nav: AutomationsNav,
    export: (Set<String>?) -> String,
    snack: SnackbarHostState,
) {
    val c = Oz.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var qr by remember { mutableStateOf<String?>(null) }
    // الاستيراد والتصدير عبر منتقي الملفات في النظام (لا صلاحيات تخزين)
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(MAX_FILE).toByteArray().decodeToString() }
            }.getOrNull()
            onEvent(AutomationsEvent.Import(text.orEmpty()))
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(export(null).toByteArray()) } }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf(R.string.au_tab_mine, R.string.au_tab_templates, R.string.au_tab_history).forEachIndexed { i, l ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(l)) })
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (tab) {
                0 -> {
                    item { PauseCard(state, onEvent) }
                    item {
                        FlowRow(
                            Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            PillButton(stringResource(R.string.au_new), { if (state.canAdd) nav.onEdit(null) else onEvent(AutomationsEvent.NoSlots) })
                            PillButton(stringResource(R.string.au_import), { importer.launch(arrayOf("application/json", "text/plain")) }, filled = false)
                            if (state.items.isNotEmpty()) {
                                PillButton(stringResource(R.string.au_export), {
                                    exporter.launch("automations.json")
                                }, filled = false, icon = DsR.drawable.ic_share)
                            }
                        }
                    }
                    if (state.items.isEmpty()) {
                        item { Text(stringResource(R.string.au_empty), color = c.inkMuted) }
                    }
                    items(state.items, key = { it.id }) { a ->
                        AutomationCard(a, state.canPin, onEvent, onEdit = { nav.onEdit(a.id) }, onQr = { qr = export(setOf(a.id)) })
                    }
                    item {
                        val slots = state.slots
                        if (slots != null) Text(latinString(R.string.au_slots, state.items.size, slots), color = c.inkMuted)
                    }
                }

                1 -> items(Templates.all, key = { it.key }) { t ->
                    val name = stringResource(AutoLabels.template(t.key))
                    RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), onClick = {
                        onEvent(AutomationsEvent.FromTemplate(t.key, name))
                    }) {
                        Text(name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                        val sample = t.build("", name)
                        Text(
                            stringResource(AutoLabels.trigger(sample.trigger)) + " → " +
                                sample.actions.joinToString(" · ") { context.getString(AutoLabels.action(it.action)) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkMuted,
                        )
                    }
                }

                else -> {
                    if (state.history.isEmpty()) item { Text(stringResource(R.string.au_history_empty), color = c.inkMuted) }
                    items(state.history, key = { it.id }) { r ->
                        val name = state.items.firstOrNull { it.id == r.automationId }?.name ?: "—"
                        val color = when (r.outcome) {
                            RunOutcome.SUCCESS -> c.success
                            RunOutcome.SKIPPED -> c.inkMuted
                            RunOutcome.FAILED -> c.error
                        }
                        val time = DateFormat.getTimeFormat(context).format(r.at) + " · " + DateFormat.getMediumDateFormat(context).format(r.at)
                        RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
                            Text(name, style = MaterialTheme.typography.titleSmall, color = c.ink)
                            Text(time, style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                            StatusLine(
                                if (r.outcome == RunOutcome.FAILED) DsR.drawable.ic_warning else DsR.drawable.ic_check_circle,
                                stringResource(AutoLabels.reason(r.reason)),
                                color,
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(snack)
    }
    qr?.let { text ->
        QrDialog(text, onShare = {
            val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, text)
            context.startActivity(Intent.createChooser(send, null))
        }, onDismiss = { qr = null })
    }
}

/** الإيقاف العام: ساعة، أو حتى الاستئناف. */
@Composable
private fun PauseCard(state: AutomationsUiState, onEvent: (AutomationsEvent) -> Unit) {
    val c = Oz.colors
    val paused = state.pause.isPaused(System.currentTimeMillis())
    RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
        StatusLine(
            if (paused) DsR.drawable.ic_warning else DsR.drawable.ic_check_circle,
            stringResource(if (paused) R.string.au_paused else R.string.au_running),
            if (paused) c.warning else c.success,
        )
        Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (paused) {
                PillButton(stringResource(R.string.au_resume), { onEvent(AutomationsEvent.Resume) })
            } else {
                PillButton(stringResource(R.string.au_pause_hour), { onEvent(AutomationsEvent.PauseHour) }, filled = false)
                PillButton(stringResource(R.string.au_pause_always), { onEvent(AutomationsEvent.PauseIndefinite) }, filled = false)
            }
        }
    }
}

@Composable
private fun AutomationCard(a: Automation, canPin: Boolean, onEvent: (AutomationsEvent) -> Unit, onEdit: () -> Unit, onQr: () -> Unit) {
    val c = Oz.colors
    val context = LocalContext.current
    RivetedCard(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth(), onClick = onEdit, onClickLabel = stringResource(R.string.au_edit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(
                    stringResource(AutoLabels.trigger(a.trigger)) + " → " + a.actions.joinToString(" · ") { context.getString(AutoLabels.action(it.action)) },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
            MechaSwitch(checked = a.enabled, onCheckedChange = { onEvent(AutomationsEvent.Toggle(a, it)) })
        }
        // الأزرار تلتف لسطر جديد كاملة بدل تكسير الكلمة على الشاشات الضيقة والخط الكبير
        FlowRow(
            Modifier.padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            PillButton(stringResource(R.string.au_run_now), { onEvent(AutomationsEvent.RunNow(a.id)) })
            PillButton(stringResource(R.string.au_qr), onQr, filled = false, icon = DsR.drawable.ic_share)
            if (canPin) {
                PillButton(stringResource(R.string.au_add_home), { onEvent(AutomationsEvent.PinToHome(a)) }, filled = false, icon = DsR.drawable.ic_home)
            }
            PillButton(stringResource(R.string.au_delete), { onEvent(AutomationsEvent.Delete(a.id)) }, filled = false, icon = DsR.drawable.ic_delete)
        }
    }
}

/** رمز QR لملف المشاركة (بلا بيانات اعتماد)، مع زر مشاركة كنص. */
@Composable
private fun QrDialog(text: String, onShare: () -> Unit, onDismiss: () -> Unit) {
    val bitmap = remember(text) { runCatching { qrBitmap(text) }.getOrNull() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.au_qr)) },
        text = {
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = stringResource(R.string.au_qr_desc), modifier = Modifier.size(260.dp))
            } else {
                Text(stringResource(R.string.au_qr_too_big))
            }
        },
        confirmButton = { TextButton(onClick = onShare) { Text(stringResource(R.string.au_share)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.au_close)) } },
    )
}

private fun qrBitmap(text: String, size: Int = 600): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val px = IntArray(size * size) { i -> if (m[i % size, i / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

private const val MAX_FILE = 512 * 1024
