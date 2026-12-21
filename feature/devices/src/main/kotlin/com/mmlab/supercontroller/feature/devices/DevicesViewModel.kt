package com.mmlab.supercontroller.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mmlab.supercontroller.core.devices.DeviceHubImpl
import com.mmlab.supercontroller.core.devices.Discovery
import com.mmlab.supercontroller.core.devices.Found
import com.mmlab.supercontroller.core.devices.Link
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.PhoneConnectors
import com.mmlab.supercontroller.core.devices.Remote
import com.mmlab.supercontroller.core.devices.TvSetup
import com.mmlab.supercontroller.core.devices.cloud.CloudSetup
import com.mmlab.supercontroller.core.devices.hid.BondedComputer
import com.mmlab.supercontroller.core.devices.hid.Hid
import com.mmlab.supercontroller.core.devices.hid.HidState
import com.mmlab.supercontroller.core.devices.hid.PcCommand
import com.mmlab.supercontroller.core.devices.ir.IrConnector
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.TvKey
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** النافذة المفتوحة فوق قائمة الأجهزة. */
sealed interface Setup {
    /** نموذج إعداد منصة (الحقول بحسب المنصة). */
    data class Form(val platform: Platform, val host: String = "", val name: String = "", val awaitingCode: Boolean = false) : Setup

    /** اختيار الأجهزة التي يوافق المستخدم على إضافتها. */
    data class Choose(val link: Link, val remotes: List<Remote>, val chosen: Set<String>) : Setup

    data class Edit(val device: Device) : Setup

    /** لوحة تحكم التلفاز. */
    data class TvRemote(val device: Device) : Setup

    /** اختيار ريموت أشعة تحت الحمراء من القاعدة. */
    data class IrPick(val query: String, val results: List<IrChoice>) : Setup

    /** أزرار ريموت الأشعة كما في القاعدة. */
    data class IrRemote(val device: Device, val buttons: List<String>) : Setup

    /** إضافة جهاز Bluetooth: شرح وزر يفتح نافذة النظام لاختياره. */
    data object Ble : Setup

    /** إضافة كمبيوتر: الأجهزة المقترنة ليختار منها. */
    data class PcPair(val bonded: List<BondedComputer>) : Setup

    /** لوحة الكمبيوتر: لمس، لوحة مفاتيح، ريموت. */
    data class Pc(val device: Device, val tab: PcTab = PcTab.TOUCHPAD) : Setup

    /** منصة سحابية: شرح، ثم [url] لتفتحه الشاشة في المتصفح، ثم انتظار العودة ([waiting]). */
    data class Cloud(val platform: Platform, val url: String? = null, val waiting: Boolean = false) : Setup
}

enum class PcTab { TOUCHPAD, KEYBOARD, REMOTE }

/** نتيجة بحث في قاعدة الأشعة. */
data class IrChoice(val id: String, val title: String, val category: String)

data class DevicesUiState(
    val devices: List<Device> = emptyList(),
    val scanning: Boolean = false,
    val found: List<Found> = emptyList(),
    val setup: Setup? = null,
    val busy: Boolean = false,
    /** خطأ الإعداد الحالي (مفتاح نص)؛ null = لا خطأ. */
    val error: SetupError? = null,
    /** للهاتف باعث أشعة تحت الحمراء؟ (وإلا يُخفى خيار IR) */
    val irAvailable: Boolean = false,
    /** للهاتف Bluetooth LE؟ (وإلا يُخفى خيار Bluetooth) */
    val bleAvailable: Boolean = false,
    /** للهاتف Bluetooth يمكنه العمل لوحة مفاتيح وفأرة؟ */
    val pcAvailable: Boolean = false,
    val pc: HidState = HidState.Unavailable,
    /** حروف لم تُكتب في آخر إرسال (ليست على لوحة US). */
    val pcSkipped: String = "",
    /** المنصات السحابية المهيّأة على الخادم (فارغة بلا خادم). */
    val cloudPlatforms: Set<Platform> = emptySet(),
)

enum class SetupError {
    PRESS_BUTTON,
    BAD_CREDENTIALS,
    UNREACHABLE,
    NOT_ALLOWED,
    INVALID,
    NEEDS_PERMISSION,
    WRONG_CODE,
    NO_GATT,
    BLUETOOTH,
    BLE_PERMISSION,
    CLOUD_DENIED,
}

sealed interface DevicesEvent {
    data object Scan : DevicesEvent
    data class Add(val platform: Platform, val host: String = "", val name: String = "") : DevicesEvent
    data class Submit(val fields: Map<String, String>) : DevicesEvent
    data class Toggle(val remoteId: String) : DevicesEvent
    data object Confirm : DevicesEvent
    data object Dismiss : DevicesEvent
    data class Power(val device: Device, val on: Boolean) : DevicesEvent
    data class Open(val device: Device) : DevicesEvent
    data class SaveEdit(val name: String, val room: String) : DevicesEvent
    data object Remove : DevicesEvent
    data class OpenRemote(val device: Device) : DevicesEvent
    data class Key(val key: TvKey) : DevicesEvent
    data class IrSearch(val query: String) : DevicesEvent
    data class IrPick(val remoteId: String) : DevicesEvent
    data class IrButton(val name: String) : DevicesEvent

    /** فتح نافذة النظام لاختيار جهاز Bluetooth (تتولاها الشاشة بعد الإذن). */
    data object BlePair : DevicesEvent
    data class BleChosen(val address: String, val name: String) : DevicesEvent

    /** تعذّر فتح النافذة أو رُفض الإذن. */
    data class BleFailed(val permission: Boolean) : DevicesEvent

    /** الكمبيوتر: تحديث قائمة المقترنة، واختيار واحد، وجعل الهاتف مرئيًا والإملاء الصوتي (تتولاهما الشاشة). */
    data object PcRefresh : DevicesEvent
    data class PcChoose(val computer: BondedComputer) : DevicesEvent
    data object PcVisible : DevicesEvent
    data object PcVoice : DevicesEvent
    data object PcConnect : DevicesEvent
    data class PcShowTab(val tab: PcTab) : DevicesEvent
    data class Pc(val command: PcCommand) : DevicesEvent
    data class PcType(val text: String) : DevicesEvent
    data object PcDenied : DevicesEvent

    /** المنصات السحابية: طلب رابط الدخول، وفتحه في المتصفح، والمتابعة يدويًا إن لم تصل العودة. */
    data object CloudSignIn : DevicesEvent
    data object CloudOpened : DevicesEvent
    data object CloudContinue : DevicesEvent
}

@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val hub: DeviceHubImpl,
    private val tvs: TvSetup,
    private val phone: PhoneConnectors,
    private val discovery: Discovery,
    private val cloud: CloudSetup,
) : ViewModel() {
    private val ir: IrConnector get() = phone.ir
    private val local = MutableStateFlow(
        DevicesUiState(irAvailable = phone.ir.available, bleAvailable = phone.scanner.supported, pcAvailable = phone.hid.supported),
    )
    private var irSearch: Job? = null
    private var scan: Job? = null

    val uiState: StateFlow<DevicesUiState> = combine(hub.devices, local, phone.hid.state) { d, s, pc -> s.copy(devices = d, pc = pc) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), DevicesUiState())

    init {
        viewModelScope.launch { runCatching { hub.refresh() } }
        viewModelScope.launch { cloud.platforms().let { p -> local.update { it.copy(cloudPlatforms = p) } } }
        // العودة من صفحة الدخول (رابط supercontroller://cloud): نجلب الأجهزة أو نعرض السبب
        viewModelScope.launch {
            cloud.returns.filterNotNull().collect { r ->
                cloud.consumed()
                val platform = r.platform
                if (r.ok && platform != null) {
                    cloudFinish(platform)
                } else {
                    val error = if (r.code == "cloud_denied") SetupError.CLOUD_DENIED else SetupError.UNREACHABLE
                    local.update { it.copy(busy = false, error = error) }
                }
            }
        }
    }

    fun onEvent(e: DevicesEvent) {
        when (e) {
            DevicesEvent.Scan -> scan()

            is DevicesEvent.Add -> when (e.platform) {
                Platform.IR -> searchIr("")
                Platform.BLE -> local.update { it.copy(setup = Setup.Ble, error = null) }
                Platform.PC_HID -> pcStart()
                Platform.SMARTTHINGS, Platform.TUYA -> local.update { it.copy(setup = Setup.Cloud(e.platform), error = null) }
                else -> local.update { it.copy(setup = Setup.Form(e.platform, e.host, e.name), error = null) }
            }

            is DevicesEvent.Submit -> submit(e.fields)

            is DevicesEvent.Toggle -> local.update { s ->
                val c = s.setup as? Setup.Choose ?: return@update s
                s.copy(setup = c.copy(chosen = if (e.remoteId in c.chosen) c.chosen - e.remoteId else c.chosen + e.remoteId))
            }

            DevicesEvent.Confirm -> confirm()

            DevicesEvent.Dismiss -> dismiss()

            is DevicesEvent.Power -> viewModelScope.launch { hub.power(e.device.id, e.on) }

            is DevicesEvent.Open -> local.update { it.copy(setup = Setup.Edit(e.device), error = null) }

            is DevicesEvent.SaveEdit -> edit(e)

            DevicesEvent.Remove -> remove()

            is DevicesEvent.OpenRemote -> openRemote(e.device)

            is DevicesEvent.Key -> send(TvKey.ATTRIBUTE, e.key.name)

            is DevicesEvent.IrSearch -> searchIr(e.query)

            is DevicesEvent.IrPick -> pickIr(e.remoteId)

            is DevicesEvent.IrButton -> send(IrConnector.ATTR_BUTTON, e.name)

            DevicesEvent.BlePair -> local.update { it.copy(error = null) }

            is DevicesEvent.BleChosen -> addBle(e)

            is DevicesEvent.BleFailed -> local.update { it.copy(busy = false, error = if (e.permission) SetupError.BLE_PERMISSION else SetupError.BLUETOOTH) }

            DevicesEvent.PcRefresh -> pcStart()

            is DevicesEvent.PcChoose -> pcChoose(e.computer)

            DevicesEvent.PcVisible, DevicesEvent.PcVoice -> Unit

            DevicesEvent.PcConnect -> pcConnect()

            is DevicesEvent.PcShowTab -> local.update { s -> (s.setup as? Setup.Pc)?.let { s.copy(setup = it.copy(tab = e.tab)) } ?: s }

            is DevicesEvent.Pc -> phone.hid.send(e.command)

            is DevicesEvent.PcType -> pcType(e.text)

            DevicesEvent.PcDenied -> local.update { it.copy(error = SetupError.BLE_PERMISSION) }

            DevicesEvent.CloudSignIn -> cloudSignIn()

            DevicesEvent.CloudOpened -> local.update { s ->
                (s.setup as? Setup.Cloud)?.let { s.copy(setup = it.copy(url = null, waiting = true)) } ?: s
            }

            DevicesEvent.CloudContinue -> (local.value.setup as? Setup.Cloud)?.let { cloudFinish(it.platform) }
        }
    }

    private fun scan() {
        if (scan?.isActive == true) return
        local.update { it.copy(scanning = true, found = emptyList()) }
        scan = viewModelScope.launch {
            // البحث يستمر ثواني قليلة ثم يتوقف وحده
            withTimeoutOrNull(SCAN_MS) {
                discovery.scan().collect { f ->
                    local.update { s -> if (s.found.any { it.platform == f.platform && it.host == f.host }) s else s.copy(found = s.found + f) }
                }
            }
            local.update { it.copy(scanning = false) }
        }
    }

    private fun submit(f: Map<String, String>) {
        val form = local.value.setup as? Setup.Form ?: return
        local.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val r = when (form.platform) {
                Platform.HUE -> hub.pairHue(f["host"].orEmpty())

                Platform.HOME_ASSISTANT -> hub.addHomeAssistant(f["url"].orEmpty(), f["token"].orEmpty())

                Platform.ROKU -> hub.addRoku(f["host"].orEmpty(), form.name.ifBlank { "Roku" })

                Platform.WAKE_ON_LAN -> hub.addWakeOnLan(f["name"].orEmpty(), f["mac"].orEmpty(), f["broadcast"].orEmpty())

                Platform.SAMSUNG_TV -> tvs.addSamsung(f["host"].orEmpty())

                Platform.LG_WEBOS -> tvs.addWebOs(f["host"].orEmpty())

                Platform.ANDROID_TV -> if (form.awaitingCode) {
                    tvs.finishAndroidTv(form.host, f["code"].orEmpty())
                } else {
                    tvs.startAndroidTv(f["host"].orEmpty())
                }

                Platform.FIRE_TV -> tvs.addFireTv(f["host"].orEmpty())

                Platform.MQTT -> hub.addMqtt(
                    f["name"].orEmpty(), f["host"].orEmpty(), f["port"]?.toIntOrNull() ?: 0, f["tls"] == "true",
                    f["topic"].orEmpty(), f["on"].orEmpty(), f["off"].orEmpty(), f["user"].orEmpty(), f["password"].orEmpty(),
                )

                else -> LinkResult.Invalid
            }
            local.update { s ->
                when (r) {
                    is LinkResult.Ready -> s.copy(busy = false, setup = Setup.Choose(r.link, r.remotes, r.remotes.map { it.remoteId }.toSet()))

                    // Android TV يعرض الرمز الآن: الخطوة الثانية في النموذج نفسه
                    LinkResult.EnterCode -> s.copy(busy = false, setup = form.copy(host = f["host"].orEmpty().trim(), awaitingCode = true))

                    LinkResult.BadCredentials if form.awaitingCode ->
                        s.copy(busy = false, setup = form.copy(awaitingCode = false), error = SetupError.WRONG_CODE)

                    else -> s.copy(busy = false, error = r.toError())
                }
            }
        }
    }

    private fun confirm() {
        val c = local.value.setup as? Setup.Choose ?: return
        viewModelScope.launch {
            hub.confirm(c.link, c.remotes.filter { it.remoteId in c.chosen })
            local.update { it.copy(setup = null, found = it.found.filterNot { f -> f.host == c.link.host }) }
        }
    }

    /** إغلاق نافذة الاختيار دون موافقة لا يحفظ شيئًا (ويحذف السر المؤقت). */
    private fun dismiss() {
        val c = local.value.setup as? Setup.Choose
        local.update { it.copy(setup = null, error = null, busy = false) }
        if (c != null) viewModelScope.launch { hub.confirm(c.link, emptyList()) }
    }

    private fun edit(e: DevicesEvent.SaveEdit) {
        val d = (local.value.setup as? Setup.Edit)?.device ?: return
        viewModelScope.launch {
            hub.rename(d.id, e.name, e.room)
            local.update { it.copy(setup = null) }
        }
    }

    private fun remove() {
        val d = (local.value.setup as? Setup.Edit)?.device ?: return
        viewModelScope.launch {
            hub.remove(d.id)
            local.update { it.copy(setup = null) }
        }
    }

    private fun openRemote(d: Device) {
        if (d.platform == Platform.PC_HID) {
            local.update { it.copy(setup = Setup.Pc(d), error = null, pcSkipped = "") }
            pcConnect()
            return
        }
        if (d.platform != Platform.IR) {
            local.update { it.copy(setup = Setup.TvRemote(d), error = null) }
            return
        }
        viewModelScope.launch { local.update { it.copy(setup = Setup.IrRemote(d, ir.buttons(d.id)), error = null) } }
    }

    // البحث يُلغى ويُعاد مع كل حرف
    private fun searchIr(query: String) {
        irSearch?.cancel()
        irSearch = viewModelScope.launch {
            val results = ir.search(query).map { IrChoice(it.id, it.title, it.category.replace('_', ' ')) }
            local.update { it.copy(setup = Setup.IrPick(query, results), error = null) }
        }
    }

    private fun pickIr(id: String) {
        viewModelScope.launch {
            local.update { s ->
                when (val r = ir.add(id)) {
                    is LinkResult.Ready -> s.copy(setup = Setup.Choose(r.link, r.remotes, r.remotes.map { it.remoteId }.toSet()))
                    else -> s.copy(error = r.toError())
                }
            }
        }
    }

    private fun addBle(e: DevicesEvent.BleChosen) {
        local.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val r = phone.ble.add(e.address, e.name)
            local.update { s ->
                if (r is LinkResult.Ready) {
                    s.copy(busy = false, setup = Setup.Choose(r.link, r.remotes, r.remotes.map { it.remoteId }.toSet()))
                } else {
                    // رفض إذن Bluetooth له نص خاص؛ وتعذّر الاتصال يعني غالبًا أن Bluetooth مغلق أو الجهاز بعيد
                    s.copy(busy = false, error = if (r == LinkResult.NeedsPermission) SetupError.BLE_PERMISSION else r.toError())
                }
            }
        }
    }

    // تسجيل الهاتف كلوحة مفاتيح وعرض الأجهزة المقترنة
    private fun pcStart() {
        phone.hid.start()
        local.update { it.copy(setup = Setup.PcPair(phone.hid.bonded()), error = null) }
    }

    private fun pcChoose(c: BondedComputer) {
        val r = phone.pc.add(c.address, c.name)
        local.update { s ->
            if (r is LinkResult.Ready) s.copy(setup = Setup.Choose(r.link, r.remotes, r.remotes.map { it.remoteId }.toSet())) else s.copy(error = r.toError())
        }
    }

    private fun pcConnect() {
        val d = (local.value.setup as? Setup.Pc)?.device ?: return
        viewModelScope.launch { phone.pc.address(d.id)?.let { phone.hid.ensure(it) } }
    }

    /** يكتب النص ويُبقي الحروف التي لا تُكتب ليُشرح سببها. */
    private fun pcType(text: String) {
        if (text.isEmpty()) return
        phone.hid.send(PcCommand.Type(text))
        local.update { it.copy(pcSkipped = Hid.unsupported(text).joinToString(" ")) }
    }

    // الخادم يعطي رابط صفحة الدخول لدى المنصة؛ الشاشة تفتحه في المتصفح
    private fun cloudSignIn() {
        val c = local.value.setup as? Setup.Cloud ?: return
        local.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val url = runCatching { cloud.signInUrl(c.platform) }.getOrNull()
            local.update { s ->
                if (url == null) s.copy(busy = false, error = SetupError.UNREACHABLE) else s.copy(busy = false, setup = c.copy(url = url))
            }
        }
    }

    private fun cloudFinish(platform: Platform) {
        local.update { it.copy(busy = true, error = null, setup = it.setup as? Setup.Cloud ?: Setup.Cloud(platform, waiting = true)) }
        viewModelScope.launch {
            val r = cloud.finish(platform)
            local.update { s ->
                if (r is LinkResult.Ready) {
                    s.copy(busy = false, setup = Setup.Choose(r.link, r.remotes, r.remotes.map { it.remoteId }.toSet()))
                } else {
                    s.copy(busy = false, error = r.toError())
                }
            }
        }
    }

    /** زر من لوحة التلفاز أو ريموت الأشعة؛ الفشل يظهر سطرًا تحت اللوحة. */
    private fun send(attribute: String, value: String) {
        val d = when (val s = local.value.setup) {
            is Setup.TvRemote -> s.device
            is Setup.IrRemote -> s.device
            else -> return
        }
        viewModelScope.launch {
            val r = hub.setValue(d.id, attribute, value)
            local.update { it.copy(error = if (r == ActionResult.Done) null else SetupError.UNREACHABLE) }
        }
    }

    private fun LinkResult.toError() = when (this) {
        LinkResult.PressBridgeButton -> SetupError.PRESS_BUTTON
        LinkResult.BadCredentials -> SetupError.BAD_CREDENTIALS
        LinkResult.NotAllowed -> SetupError.NOT_ALLOWED
        LinkResult.NeedsPermission -> SetupError.NEEDS_PERMISSION
        LinkResult.Invalid -> SetupError.INVALID
        LinkResult.NoStandardServices -> SetupError.NO_GATT
        else -> SetupError.UNREACHABLE
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
        const val SCAN_MS = 12_000L
    }
}
