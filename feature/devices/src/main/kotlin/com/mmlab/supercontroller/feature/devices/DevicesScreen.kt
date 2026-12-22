package com.mmlab.supercontroller.feature.devices

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mmlab.supercontroller.core.devices.LocalNetwork
import com.mmlab.supercontroller.core.devices.ble.BlePermissions
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.Readings
import com.mmlab.supercontroller.core.domain.devices.TvKey
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.MechaSwitch
import com.mmlab.supercontroller.designsystem.component.OzTopBar
import com.mmlab.supercontroller.designsystem.component.PillButton
import com.mmlab.supercontroller.designsystem.component.RivetedCard
import com.mmlab.supercontroller.designsystem.component.SectionTitle
import com.mmlab.supercontroller.designsystem.component.StatusLine
import com.mmlab.supercontroller.designsystem.theme.Oz
import com.mmlab.supercontroller.designsystem.theme.Spacing

/** أجهزتي: قائمة واحدة مرتبة بالغرف، وزر بحث واحد، وإضافة يدوية لكل منصة محلية. */
@Composable
fun DevicesRoute(onBack: () -> Unit, viewModel: DevicesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // الحدث الذي ينتظر منح إذن الشبكة المحلية (Android 17+)
    var pending by remember { mutableStateOf<DevicesEvent?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending?.takeIf { granted }?.let(viewModel::onEvent)
        pending = null
    }
    // نافذة النظام لاختيار جهاز Bluetooth، ثم إذن الاتصال قبلها (Android 12+)
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        BlePairing.chosen(r.data)?.let { viewModel.onEvent(DevicesEvent.BleChosen(it.address, it.name)) }
    }
    val openChooser = {
        BlePairing.associate(context, { chooser.launch(IntentSenderRequest.Builder(it).build()) }) { viewModel.onEvent(DevicesEvent.BleFailed(false)) }
    }
    val connect = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) openChooser() else viewModel.onEvent(DevicesEvent.BleFailed(true))
    }
    // الكمبيوتر: إذن الاتصال والظهور، ثم جعل الهاتف مرئيًا، والإملاء الصوتي يُكتب على الكمبيوتر
    val pcPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        viewModel.onEvent(if (granted.values.all { it }) DevicesEvent.PcRefresh else DevicesEvent.PcDenied)
    }
    val visible = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.onEvent(DevicesEvent.PcRefresh) }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { viewModel.onEvent(DevicesEvent.PcType(it)) }
    }
    // رابط الدخول للمنصة السحابية يُفتح في المتصفح مرة واحدة
    val cloudUrl = (state.setup as? Setup.Cloud)?.url
    LaunchedEffect(cloudUrl) {
        val url = cloudUrl ?: return@LaunchedEffect
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        viewModel.onEvent(DevicesEvent.CloudOpened)
    }
    DevicesScreen(state, onBack) { e ->
        val needsLan = e is DevicesEvent.Scan || e is DevicesEvent.Submit
        if (e == DevicesEvent.PcVisible) {
            runCatching {
                visible.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, VISIBLE_SECONDS))
            }
        } else if (e == DevicesEvent.PcVoice) {
            runCatching {
                voice.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
                )
            }
        } else if ((e as? DevicesEvent.Add)?.platform == Platform.PC_HID && !BlePermissions.granted(context, PC_PERMISSIONS)) {
            viewModel.onEvent(e)
            pcPermission.launch(PC_PERMISSIONS)
        } else if (e == DevicesEvent.BlePair) {
            viewModel.onEvent(e)
            if (BlePermissions.granted(context, BlePermissions.CONNECT)) openChooser() else connect.launch(BlePermissions.CONNECT)
        } else if (needsLan && !LocalNetwork.granted(context)) {
            pending = e
            permission.launch(LocalNetwork.PERMISSION)
        } else {
            viewModel.onEvent(e)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(state: DevicesUiState, onBack: () -> Unit, onEvent: (DevicesEvent) -> Unit) {
    val c = Oz.colors
    val card = Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()
    Column(Modifier.fillMaxSize()) {
        OzTopBar(stringResource(R.string.dv_title), onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Spacing.screen), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            item {
                RivetedCard(card) {
                    Text(stringResource(R.string.dv_find_why), color = c.ink)
                    PillButton(
                        stringResource(if (state.scanning) R.string.dv_scanning else R.string.dv_find),
                        { onEvent(DevicesEvent.Scan) },
                        Modifier.fillMaxWidth(),
                        enabled = !state.scanning,
                        icon = DsR.drawable.ic_search,
                    )
                }
            }
            if (state.found.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.dv_found)) }
                items(state.found, key = { "${it.platform}:${it.host}" }) { f ->
                    RivetedCard(card, onClick = { onEvent(DevicesEvent.Add(f.platform, f.host, f.name)) }, onClickLabel = stringResource(R.string.dv_add)) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text("${stringResource(platformName(f.platform))} · ${f.host}", color = c.inkMuted)
                    }
                }
            } else if (!state.scanning && state.devices.isEmpty()) {
                item { Text(stringResource(R.string.dv_empty), style = MaterialTheme.typography.bodyLarge, color = c.ink) }
            }
            // الأجهزة مجمّعة بالغرفة؛ ما بلا غرفة تحت «بلا غرفة»
            state.devices.groupBy { it.room }.forEach { (room, list) ->
                item(key = "room:$room") { SectionTitle(room.ifBlank { stringResource(R.string.dv_no_room) }) }
                items(list, key = { it.id }) { d -> DeviceCard(d, card, onEvent) }
            }
            item {
                SectionTitle(stringResource(R.string.dv_add_manually))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    // خيارا الأشعة وBluetooth يظهران فقط إن دعمهما الهاتف
                    val options = MANUAL + listOfNotNull(
                        Platform.IR.takeIf { state.irAvailable },
                        Platform.BLE.takeIf { state.bleAvailable },
                        Platform.PC_HID.takeIf { state.pcAvailable },
                    ) + CLOUD.filter { it in state.cloudPlatforms }
                    options.forEach { p ->
                        PillButton(stringResource(platformName(p)), { onEvent(DevicesEvent.Add(p)) }, filled = false)
                    }
                }
            }
            item {
                RivetedCard(card) {
                    StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_alexa_title), c.ink)
                    Text(stringResource(R.string.dv_alexa_body), color = c.inkMuted)
                }
            }
            item {
                RivetedCard(card) {
                    StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_google_title), c.ink)
                    Text(stringResource(R.string.dv_google_body), color = c.inkMuted)
                }
            }
        }
    }
    when (val s = state.setup) {
        is Setup.Form -> FormDialog(s, state.busy, state.error, onEvent)
        is Setup.Choose -> ChooseDialog(s, onEvent)
        is Setup.Edit -> EditDialog(s.device, onEvent)
        is Setup.TvRemote -> TvRemoteDialog(s.device, state.error, onEvent)
        is Setup.IrPick -> IrPickDialog(s, state.error, onEvent)
        is Setup.IrRemote -> IrRemoteDialog(s, state.error, onEvent)
        Setup.Ble -> BleDialog(state.busy, state.error, onEvent)
        is Setup.PcPair -> PcPairDialog(s, state.pc, state.error, onEvent)
        is Setup.Pc -> PcDialog(s, state.pc, state.pcSkipped, onEvent)
        is Setup.Cloud -> CloudDialog(s, state.busy, state.error, onEvent)
        null -> Unit
    }
}

@Composable
private fun DeviceCard(d: Device, modifier: Modifier, onEvent: (DevicesEvent) -> Unit) {
    val c = Oz.colors
    RivetedCard(modifier, onClick = { onEvent(DevicesEvent.Open(d)) }, onClickLabel = stringResource(R.string.dv_edit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(
                    if (d.reachable) stringResource(platformName(d.platform)) else stringResource(R.string.dv_unreachable),
                    color = if (d.reachable) c.inkMuted else c.error,
                )
                readingsText(d.readings)?.let { Text(it, color = c.ink) }
            }
            when {
                // مستشعر Bluetooth: قراءات فقط
                d.platform == Platform.BLE && d.kind == DeviceKind.SENSOR -> Unit

                // جهاز Bluetooth بالتنبيه الفوري: رنين لإيجاده
                d.platform == Platform.BLE -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    PillButton(stringResource(R.string.dv_ring), { onEvent(DevicesEvent.Power(d, true)) }, filled = false)
                    PillButton(stringResource(R.string.dv_silence), { onEvent(DevicesEvent.Power(d, false)) }, filled = false)
                }

                // Wake-on-LAN يشغّل فقط
                d.platform == Platform.WAKE_ON_LAN -> PillButton(stringResource(R.string.dv_wake), { onEvent(DevicesEvent.Power(d, true)) }, filled = false)

                // التلفاز: لوحة التحكم تحوي زر التشغيل
                d.platform in TVS || d.platform == Platform.IR || d.platform == Platform.PC_HID -> PillButton(stringResource(R.string.dv_remote), {
                    onEvent(DevicesEvent.OpenRemote(d))
                }, filled = false)

                d.platform == Platform.MQTT || d.on == null -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    PillButton(stringResource(R.string.dv_on), { onEvent(DevicesEvent.Power(d, true)) }, filled = false, enabled = d.reachable)
                    PillButton(stringResource(R.string.dv_off), { onEvent(DevicesEvent.Power(d, false)) }, filled = false, enabled = d.reachable)
                }

                else -> MechaSwitch(d.on == true, { onEvent(DevicesEvent.Power(d, it)) }, enabled = d.reachable)
            }
        }
    }
}

/** سطر القراءات بوحداتها ولغة الواجهة؛ null إن لم توجد قراءات. */
@Composable
private fun readingsText(r: Map<String, String>): String? {
    val parts = listOfNotNull(
        r[Readings.TEMPERATURE]?.let { stringResource(R.string.dv_r_temperature, it) },
        r[Readings.HUMIDITY]?.let { stringResource(R.string.dv_r_humidity, it) },
        r[Readings.BATTERY]?.let { stringResource(R.string.dv_r_battery, it) },
    )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** الحقول لكل منصة: (المفتاح، النص، نوع لوحة المفاتيح، سري؟) */
private data class Field(val key: String, val label: Int, val type: KeyboardType = KeyboardType.Text, val secret: Boolean = false)

private fun fieldsFor(s: Setup.Form): List<Field> = when (s.platform) {
    Platform.HUE -> listOf(Field("host", R.string.dv_f_host, KeyboardType.Uri))

    Platform.ANDROID_TV -> if (s.awaitingCode) listOf(Field("code", R.string.dv_f_code)) else listOf(Field("host", R.string.dv_f_host, KeyboardType.Uri))

    Platform.SAMSUNG_TV, Platform.LG_WEBOS, Platform.FIRE_TV -> listOf(Field("host", R.string.dv_f_host, KeyboardType.Uri))

    Platform.HOME_ASSISTANT -> listOf(Field("url", R.string.dv_f_url, KeyboardType.Uri), Field("token", R.string.dv_f_token, secret = true))

    Platform.ROKU -> listOf(Field("host", R.string.dv_f_host, KeyboardType.Uri))

    Platform.WAKE_ON_LAN -> listOf(
        Field("name", R.string.dv_f_name),
        Field("mac", R.string.dv_f_mac),
        Field("broadcast", R.string.dv_f_broadcast, KeyboardType.Uri),
    )

    Platform.MQTT -> listOf(
        Field("name", R.string.dv_f_name),
        Field("host", R.string.dv_f_broker, KeyboardType.Uri),
        Field("port", R.string.dv_f_port, KeyboardType.Number),
        Field("topic", R.string.dv_f_topic),
        Field("on", R.string.dv_f_on),
        Field("off", R.string.dv_f_off),
        Field("user", R.string.dv_f_user),
        Field("password", R.string.dv_f_password, secret = true),
    )

    else -> emptyList()
}

@Composable
private fun FormDialog(s: Setup.Form, busy: Boolean, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    val values = remember(s) {
        mutableStateMapOf<String, String>().apply {
            if (s.host.isNotBlank()) {
                put(
                    if (s.platform ==
                        Platform.HOME_ASSISTANT
                    ) {
                        "url"
                    } else {
                        "host"
                    },
                    s.host,
                )
            }
        }
    }
    var tls by rememberSaveable(s) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(platformName(s.platform))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(if (s.awaitingCode) R.string.dv_g_atv_code else guideFor(s.platform)), color = Oz.colors.inkMuted)
                fieldsFor(s).forEach { f ->
                    OutlinedTextField(
                        values[f.key].orEmpty(),
                        { values[f.key] = it },
                        label = { Text(stringResource(f.label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (f.secret) KeyboardType.Password else f.type),
                        visualTransformation = if (f.secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (s.platform == Platform.MQTT) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.dv_f_tls), Modifier.weight(1f))
                        MechaSwitch(tls, { tls = it })
                    }
                }
                // التلفاز ينتظر موافقة على شاشته أثناء الاتصال
                if (busy && s.platform in TVS && !s.awaitingCode) StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_wait_tv), Oz.colors.ink)
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(errorText(it)), Oz.colors.error) }
            }
        },
        confirmButton = {
            TextButton({ onEvent(DevicesEvent.Submit(values.toMap() + ("tls" to tls.toString()))) }, enabled = !busy) {
                Text(stringResource(if (s.platform == Platform.HUE) R.string.dv_pair else R.string.dv_connect))
            }
        },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@Composable
private fun ChooseDialog(s: Setup.Choose, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(R.string.dv_choose_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.dv_choose_body), color = Oz.colors.inkMuted)
                s.remotes.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(r.remoteId in s.chosen, { onEvent(DevicesEvent.Toggle(r.remoteId)) })
                        Text(if (r.room.isBlank()) r.name else "${r.name} · ${r.room}")
                    }
                }
                if (s.remotes.isEmpty()) Text(stringResource(R.string.dv_none_on_link))
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.Confirm) }, enabled = s.chosen.isNotEmpty()) { Text(stringResource(R.string.dv_add)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@Composable
private fun EditDialog(d: Device, onEvent: (DevicesEvent) -> Unit) {
    var name by rememberSaveable(d.id) { mutableStateOf(d.name) }
    var room by rememberSaveable(d.id) { mutableStateOf(d.room) }
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(d.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.dv_f_name)) }, singleLine = true)
                OutlinedTextField(room, { room = it }, label = { Text(stringResource(R.string.dv_f_room)) }, singleLine = true)
                TextButton({ onEvent(DevicesEvent.Remove) }) { Text(stringResource(R.string.dv_remove), color = Oz.colors.error) }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.SaveEdit(name, room)) }) { Text(stringResource(R.string.dv_save)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

// إذن الاتصال وإذن الظهور للكمبيوتر (Android 12+)
internal val PC_PERMISSIONS = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
    arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT, android.Manifest.permission.BLUETOOTH_ADVERTISE)
} else {
    emptyArray()
}

internal const val VISIBLE_SECONDS = 120

private val TVS = setOf(Platform.SAMSUNG_TV, Platform.LG_WEBOS, Platform.ANDROID_TV, Platform.FIRE_TV)

private val MANUAL = listOf(
    Platform.HUE,
    Platform.HOME_ASSISTANT,
    Platform.MQTT,
    Platform.WAKE_ON_LAN,
    Platform.ROKU,
    Platform.SAMSUNG_TV,
    Platform.LG_WEBOS,
    Platform.ANDROID_TV,
    Platform.FIRE_TV,
)

// المنصات السحابية تظهر فقط إن كانت مهيّأة على الخادم
private val CLOUD = listOf(Platform.SMARTTHINGS, Platform.TUYA)

private fun platformName(p: Platform) = when (p) {
    Platform.HUE -> R.string.dv_p_hue
    Platform.HOME_ASSISTANT -> R.string.dv_p_ha
    Platform.MQTT -> R.string.dv_p_mqtt
    Platform.WAKE_ON_LAN -> R.string.dv_p_wol
    Platform.ROKU -> R.string.dv_p_roku
    Platform.SAMSUNG_TV -> R.string.dv_p_samsung
    Platform.LG_WEBOS -> R.string.dv_p_lg
    Platform.ANDROID_TV -> R.string.dv_p_atv
    Platform.FIRE_TV -> R.string.dv_p_fire
    Platform.IR -> R.string.dv_p_ir
    Platform.BLE -> R.string.dv_p_ble
    Platform.PC_HID -> R.string.dv_p_pc
    Platform.SMARTTHINGS -> R.string.dv_p_smartthings
    Platform.TUYA -> R.string.dv_p_tuya
    else -> R.string.dv_p_other
}

private fun guideFor(p: Platform) = when (p) {
    Platform.HUE -> R.string.dv_g_hue
    Platform.HOME_ASSISTANT -> R.string.dv_g_ha
    Platform.MQTT -> R.string.dv_g_mqtt
    Platform.WAKE_ON_LAN -> R.string.dv_g_wol
    Platform.SAMSUNG_TV -> R.string.dv_g_samsung
    Platform.LG_WEBOS -> R.string.dv_g_lg
    Platform.ANDROID_TV -> R.string.dv_g_atv
    Platform.FIRE_TV -> R.string.dv_g_fire
    else -> R.string.dv_g_roku
}

internal fun errorText(e: SetupError) = when (e) {
    SetupError.PRESS_BUTTON -> R.string.dv_e_press
    SetupError.BAD_CREDENTIALS -> R.string.dv_e_token
    SetupError.UNREACHABLE -> R.string.dv_e_unreachable
    SetupError.NOT_ALLOWED -> R.string.dv_e_not_allowed
    SetupError.INVALID -> R.string.dv_e_invalid
    SetupError.NEEDS_PERMISSION -> R.string.dv_e_permission
    SetupError.WRONG_CODE -> R.string.dv_e_code
    SetupError.NO_GATT -> R.string.dv_e_no_gatt
    SetupError.BLUETOOTH -> R.string.dv_e_bluetooth
    SetupError.BLE_PERMISSION -> R.string.dv_e_ble_permission
    SetupError.CLOUD_DENIED -> R.string.dv_e_cloud_denied
}

/** المنصة السحابية: الدخول في صفحة المنصة نفسها، وكلمة المرور لا تمر بالتطبيق. */
@Composable
private fun CloudDialog(s: Setup.Cloud, busy: Boolean, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(platformName(s.platform))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.dv_g_cloud), color = Oz.colors.inkMuted)
                if (s.waiting) StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_cloud_waiting), Oz.colors.ink)
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(errorText(it)), Oz.colors.error) }
            }
        },
        confirmButton = {
            if (s.waiting) {
                TextButton({ onEvent(DevicesEvent.CloudContinue) }, enabled = !busy) { Text(stringResource(R.string.dv_cloud_continue)) }
            } else {
                TextButton({ onEvent(DevicesEvent.CloudSignIn) }, enabled = !busy) { Text(stringResource(R.string.dv_cloud_signin)) }
            }
        },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@Composable
private fun BleDialog(busy: Boolean, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(R.string.dv_p_ble)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.dv_g_ble), color = Oz.colors.inkMuted)
                if (busy) StatusLine(DsR.drawable.ic_info, stringResource(R.string.dv_ble_connecting), Oz.colors.ink)
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(errorText(it)), Oz.colors.error) }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.BlePair) }, enabled = !busy) { Text(stringResource(R.string.dv_ble_choose)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

/** صفوف لوحة التلفاز: كل زر (المفتاح، النص). */
private val PAD = listOf(
    listOf(TvKey.POWER to R.string.dv_k_power, TvKey.HOME to R.string.dv_k_home, TvKey.BACK to R.string.dv_k_back),
    listOf(TvKey.UP to R.string.dv_k_up),
    listOf(TvKey.LEFT to R.string.dv_k_left, TvKey.OK to R.string.dv_k_ok, TvKey.RIGHT to R.string.dv_k_right),
    listOf(TvKey.DOWN to R.string.dv_k_down),
    listOf(TvKey.VOLUME_DOWN to R.string.dv_k_vol_down, TvKey.MUTE to R.string.dv_k_mute, TvKey.VOLUME_UP to R.string.dv_k_vol_up),
    listOf(TvKey.CHANNEL_DOWN to R.string.dv_k_ch_down, TvKey.PLAY_PAUSE to R.string.dv_k_play, TvKey.CHANNEL_UP to R.string.dv_k_ch_up),
)

@Composable
private fun TvRemoteDialog(d: Device, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(d.name) },
        text = {
            // الاتجاهات تطابق التلفاز فعليًا، فلا تنعكس في الواجهة العربية؛ النص داخل الزر يبقى باتجاه اللغة
            val textDirection = LocalLayoutDirection.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    PAD.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            row.forEach { (k, label) ->
                                CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
                                    PillButton(stringResource(label), { onEvent(DevicesEvent.Key(k)) }, filled = k == TvKey.OK)
                                }
                            }
                        }
                    }
                    error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_e_tv), Oz.colors.error) }
                }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_close)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Open(d)) }) { Text(stringResource(R.string.dv_edit)) } },
    )
}

@Composable
private fun IrPickDialog(s: Setup.IrPick, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(stringResource(R.string.dv_p_ir)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.dv_g_ir), color = Oz.colors.inkMuted)
                OutlinedTextField(
                    s.query,
                    { onEvent(DevicesEvent.IrSearch(it)) },
                    label = { Text(stringResource(R.string.dv_ir_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (s.results.isEmpty()) Text(stringResource(R.string.dv_ir_none))
                // القائمة داخل النافذة قابلة للتمرير وحدها
                LazyColumn(Modifier.heightIn(max = IR_LIST_HEIGHT)) {
                    items(s.results, key = { it.id }) { r ->
                        TextButton({ onEvent(DevicesEvent.IrPick(r.id)) }, Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(r.title, color = Oz.colors.ink)
                                Text(r.category, style = MaterialTheme.typography.bodySmall, color = Oz.colors.inkMuted)
                            }
                        }
                    }
                }
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(errorText(it)), Oz.colors.error) }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IrRemoteDialog(s: Setup.IrRemote, error: SetupError?, onEvent: (DevicesEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(DevicesEvent.Dismiss) },
        title = { Text(s.device.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.dv_ir_aim), color = Oz.colors.inkMuted)
                // أسماء الأزرار كما في قاعدة الأكواد
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    s.buttons.forEach { b -> PillButton(b.replace('_', ' '), { onEvent(DevicesEvent.IrButton(b)) }, filled = false) }
                }
                error?.let { StatusLine(DsR.drawable.ic_warning, stringResource(R.string.dv_e_ir), Oz.colors.error) }
            }
        },
        confirmButton = { TextButton({ onEvent(DevicesEvent.Dismiss) }) { Text(stringResource(R.string.dv_close)) } },
        dismissButton = { TextButton({ onEvent(DevicesEvent.Open(s.device)) }) { Text(stringResource(R.string.dv_edit)) } },
    )
}

private val IR_LIST_HEIGHT = 320.dp
