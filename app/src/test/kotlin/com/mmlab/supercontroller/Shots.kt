package com.mmlab.supercontroller

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mmlab.supercontroller.core.devices.hid.BondedComputer
import com.mmlab.supercontroller.core.devices.hid.HidState
import com.mmlab.supercontroller.core.devices.pad.PadData
import com.mmlab.supercontroller.core.devices.pad.PadProfile
import com.mmlab.supercontroller.core.devices.pad.PadStyle
import com.mmlab.supercontroller.core.domain.automation.Templates
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.monetization.ProductIds
import com.mmlab.supercontroller.core.domain.monetization.ProductKind
import com.mmlab.supercontroller.core.domain.monetization.StoreProduct
import com.mmlab.supercontroller.core.domain.monetization.StoreState
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.sync.SyncError
import com.mmlab.supercontroller.core.domain.sync.SyncStatus
import com.mmlab.supercontroller.designsystem.R as DsR
import com.mmlab.supercontroller.designsystem.component.BottomDeck
import com.mmlab.supercontroller.designsystem.component.DeckTab
import com.mmlab.supercontroller.feature.automations.AutomationsNav
import com.mmlab.supercontroller.feature.automations.AutomationsScreen
import com.mmlab.supercontroller.feature.automations.AutomationsUiState
import com.mmlab.supercontroller.feature.automations.EditorScreen
import com.mmlab.supercontroller.feature.automations.EditorUiState
import com.mmlab.supercontroller.feature.automations.R as AutoR
import com.mmlab.supercontroller.feature.devices.pad.PadActions
import com.mmlab.supercontroller.feature.devices.pad.PadHub
import com.mmlab.supercontroller.feature.devices.pad.PadPlay
import com.mmlab.supercontroller.feature.devices.pad.PadUiState
import com.mmlab.supercontroller.feature.home.Balance
import com.mmlab.supercontroller.feature.home.HomeNav
import com.mmlab.supercontroller.feature.home.HomeScreen
import com.mmlab.supercontroller.feature.home.HomeUiState
import com.mmlab.supercontroller.feature.home.UnderZeroScreen
import com.mmlab.supercontroller.feature.settings.ConnectOutcome
import com.mmlab.supercontroller.feature.settings.SettingsActions
import com.mmlab.supercontroller.feature.settings.SettingsNav
import com.mmlab.supercontroller.feature.settings.SettingsPage
import com.mmlab.supercontroller.feature.settings.SettingsPageScreen
import com.mmlab.supercontroller.feature.settings.SettingsRoute
import com.mmlab.supercontroller.feature.settings.SettingsUiState
import com.mmlab.supercontroller.feature.store.StoreScreen
import com.mmlab.supercontroller.feature.store.StoreUiState
import com.mmlab.supercontroller.mika.MikaStage
import com.mmlab.supercontroller.mika.MikaStageActions
import com.mmlab.supercontroller.mika.MikaUiState
import com.mmlab.supercontroller.search.SearchActions
import com.mmlab.supercontroller.search.SearchScreen
import com.mmlab.supercontroller.search.SearchUiState

/** حالات ثابتة مشتركة بين لقطات المراجعة ولقطات المتجر (الشاشات الحقيقية نفسها). */
object Shots {
    val home = HomeUiState(
        accessibilityEnabled = true,
        methods = setOf(ControlMethod.BLUETOOTH_MEDIA, ControlMethod.VOLUME_BUTTONS),
        quickMode = QuickMode.CAR,
        balance = Balance.Tokens(17),
        adsAllowed = true,
        untilBreak = 12,
        carConnected = true,
    )

    private val noNav = HomeNav()

    object NoActions : SettingsActions {
        override val versionName = "1.1.0"
        override val adPrivacyRequired = true
        override fun contact(attachDeviceInfo: Boolean, attachCrashReport: Boolean) = Unit
        override fun share() = Unit
        override fun rate() = Unit
        override fun moreApps() = Unit
        override fun licenses() = Unit
        override fun privacyPolicy() = Unit
        override fun adPrivacyChoices() = Unit
        override fun notificationSettings() = Unit
        override fun batteryOptimizationSettings() = Unit
        override suspend fun connectGoogle() = ConnectOutcome.CANCELLED
    }

    @Composable fun Home(state: HomeUiState = home) = Framed(0) { HomeScreen(state, {}, noNav) }

    @Composable fun Settings() = Framed(4) { SettingsRoute({}) }

    @Composable fun SettingsPageShot(
        page: SettingsPage,
        state: SettingsUiState = SettingsUiState(
            Settings(onboardingDone = true, mikaBubble = true, proMode = true),
        ),
    ) = SettingsPageScreen(page, state, {}, NoActions, SettingsNav())

    // المزامنة مفعّلة مع إذن مسحوب: رسالة وزر «أعد الربط»
    @Composable fun SettingsSync() = SettingsPageShot(
        SettingsPage.ACCOUNT,
        SettingsUiState(
            Settings(onboardingDone = true),
            sync = SyncStatus(available = true, enabled = true, account = "user@example.com", lastSyncAt = 0, error = SyncError.REVOKED),
        ),
    )

    @Composable fun Search(query: String = "", command: String? = null) = Framed(2) {
        SearchScreen(SearchUiState(query, command = command, settings = Settings(recentSearches = listOf("سيارة", "نوم"))), SearchActions())
    }

    @Composable fun PadHubShot() = PadHub(pad(PadStyle.PLAYSTATION), PadActions(), {}, {})

    @Composable fun Pad(style: PadStyle, editing: Boolean = false) = PadPlay(pad(style), PadActions(), editing)

    private fun pad(style: PadStyle) = PadUiState(
        PadData(listOf(PadProfile("a", style = style), PadProfile("b", "Racing"))),
        HidState.Connected("AA"),
        listOf(BondedComputer("AA", "Fedora PC", true)),
    )

    @Composable fun Editor(state: EditorUiState) = EditorScreen(state, {}, {}, emptyList(), emptyList())

    @Composable fun UnderZero() = UnderZeroScreen {}

    /** ميكا فوق الشاشة الرئيسية وهو يتكلم. */
    @Composable fun Mika(state: MikaUiState, talk: Float = 0f) = Box {
        Home()
        MikaStage(state, talk, 0f, voiceOnly = false, MikaStageActions({}, {}, {}, {}, {}, {}))
    }

    /** الشاشة داخل هيكل التطبيق: جدار الدرع ولوحة التبويبات. */
    @Composable private fun Framed(tab: Int, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { content() }
        val tabs = listOf(
            R.string.tab_control to DsR.drawable.ic_control,
            R.string.tab_automations to DsR.drawable.ic_bolt,
            R.string.tab_search to DsR.drawable.ic_search,
            R.string.tab_store to DsR.drawable.ic_store,
            R.string.tab_settings to DsR.drawable.ic_settings,
        )
        BottomDeck(tabs.mapIndexed { i, (label, icon) -> DeckTab(stringResource(label), icon, i == tab, magic = i == 2) {} })
    }

    @Composable fun Automations() = Framed(1) {
        AutomationsScreen(
            AutomationsUiState(
                items = listOf(
                    Templates.all[0].build("a0", stringResource(AutoR.string.tpl_car_mode)),
                    Templates.all[2].build("a2", stringResource(AutoR.string.tpl_sleep_mode)),
                    Templates.all[3].build("a3", stringResource(AutoR.string.tpl_wake_up)),
                ),
            ),
            {},
            AutomationsNav({}, {}),
            { "" },
            remember { SnackbarHostState() },
        )
    }

    @Composable fun Store() = Framed(3) {
        StoreScreen(
            StoreUiState(
                store = StoreState.Ready(
                    listOf(
                        StoreProduct(ProductIds.BASIC, ProductKind.SUBSCRIPTION, "$1.99", hasTrial = true),
                        StoreProduct(ProductIds.ADVANCED, ProductKind.SUBSCRIPTION, "$3.99"),
                        StoreProduct(ProductIds.PRO, ProductKind.SUBSCRIPTION, "$6.99"),
                        StoreProduct(ProductIds.TOKENS_500, ProductKind.TOKENS, "$0.99"),
                        StoreProduct(ProductIds.TOKENS_2000, ProductKind.TOKENS, "$2.99"),
                        StoreProduct(ProductIds.TOKENS_10000, ProductKind.TOKENS, "$9.99"),
                    ),
                ),
                rewardsAvailable = true,
            ),
            {},
            {},
            {},
            remember { SnackbarHostState() },
        )
    }

    /** أجهزتي: غرفتان وجهاز بلا غرفة وجهاز لا يستجيب، وجهاز ظهر في البحث. */
    @Composable fun Devices() = com.mmlab.supercontroller.feature.devices.DevicesScreen(
        com.mmlab.supercontroller.feature.devices.DevicesUiState(
            devices = listOf(
                Device("a/1", "Desk lamp", Platform.HUE, DeviceKind.LIGHT, "Office", on = true),
                Device("b/tv", "Living TV", Platform.ROKU, DeviceKind.TV, "Living room", on = false, reachable = false),
                Device("c/pc", "Gaming PC", Platform.WAKE_ON_LAN, DeviceKind.COMPUTER),
                Device("d/tv", "Bedroom TV", Platform.SAMSUNG_TV, DeviceKind.TV, "Bedroom"),
            ),
            found = listOf(com.mmlab.supercontroller.core.devices.Found(Platform.HUE, "Hue Bridge", "192.168.1.5")),
        ),
        {},
        {},
    )

    /** لوحة تحكم التلفاز فوق قائمة الأجهزة. */
    @Composable fun TvRemote() {
        val tv = Device("d/tv", "Bedroom TV", Platform.SAMSUNG_TV, DeviceKind.TV, "Bedroom")
        com.mmlab.supercontroller.feature.devices.DevicesScreen(
            com.mmlab.supercontroller.feature.devices.DevicesUiState(
                devices = listOf(tv),
                setup = com.mmlab.supercontroller.feature.devices.Setup.TvRemote(tv),
            ),
            {},
            {},
        )
    }

    /** لوحة الكمبيوتر (متصل) بالتبويب [tab]. */
    @Composable fun PcPanel(tab: com.mmlab.supercontroller.feature.devices.PcTab) {
        val pc = Device("e/pc", "Laptop", Platform.PC_HID, DeviceKind.COMPUTER)
        com.mmlab.supercontroller.feature.devices.DevicesScreen(
            com.mmlab.supercontroller.feature.devices.DevicesUiState(
                devices = listOf(pc),
                setup = com.mmlab.supercontroller.feature.devices.Setup.Pc(pc, tab),
                pc = com.mmlab.supercontroller.core.devices.hid.HidState.Connected("AA:BB:CC:DD:EE:FF"),
                pcSkipped = "م ر",
            ),
            {},
            {},
        )
    }
}
