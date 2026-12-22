package com.mmlab.supercontroller.feature.automations

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.ActionStep
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.automation.Trigger
import com.mmlab.supercontroller.core.domain.automation.TriggerEvent
import com.mmlab.supercontroller.core.domain.devices.BeaconSighting
import com.mmlab.supercontroller.core.domain.devices.Device
import com.mmlab.supercontroller.core.domain.devices.DeviceHub
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.devices.Scene
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import java.lang.reflect.Proxy
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** المحرر يعرض أجهزة «أجهزتي» ومشاهدها، ويحفظ مُشغِّلًا وإجراءً عليها. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    private val tv = Device("l/tv", "Living TV", Platform.SAMSUNG_TV, DeviceKind.TV)
    private val hub = object : DeviceHub {
        var refreshed = false
        override val devices = MutableStateFlow(listOf(tv))
        override val scenes = MutableStateFlow(listOf(Scene("h/relax", "Relax", Platform.HUE)))
        override val events = emptyFlow<TriggerEvent>()
        override suspend fun power(deviceId: String, on: Boolean) = ActionResult.Done
        override suspend fun runScene(sceneId: String) = ActionResult.Done
        override suspend fun setValue(deviceId: String, attribute: String, value: String) = ActionResult.Done
        override suspend fun forgetAll() = Unit
        override suspend fun refresh() {
            refreshed = true
        }
        override fun scanBeacons() =
            flowOf(BeaconSighting("ibeacon:x:1:1", "Far", -90), BeaconSighting("mac:AA", "Keys", -50), BeaconSighting("ibeacon:x:1:1", "Far", -70))
    }
    private val prefs = MutableStateFlow(Settings())

    // المحرر يقرأ الإعدادات فقط، فيكفي وكيل يعيد التدفق
    private val settings = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SettingsRepository::class.java)) { _, _, _ -> prefs } as SettingsRepository
    private val saved = mutableListOf<Automation>()
    private val repo = object : AutomationRepository {
        override val automations = MutableStateFlow(emptyList<Automation>())
        override suspend fun all() = saved.toList()
        override suspend fun get(id: String) = saved.firstOrNull { it.id == id }
        override suspend fun save(automation: Automation) {
            saved += automation
        }
        override suspend fun delete(id: String) = Unit
        override suspend fun restore(id: String) = Unit
    }

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun reset() = Dispatchers.resetMain()

    @Test fun devicesAndScenesComeFromTheHub() {
        val vm = EditorViewModel(SavedStateHandle(), repo, { "a1" }, Optional.of(hub), settings)
        assertThat(vm.uiState.value.homeDevices).containsExactly(tv)
        assertThat(vm.uiState.value.scenes.map { it.name }).containsExactly("Relax")
        assertThat(hub.refreshed).isTrue()
        // جهاز جديد في «أجهزتي» يظهر في المحرر فورًا
        hub.devices.value = listOf(tv, tv.copy(id = "l/2", name = "Lamp"))
        assertThat(vm.uiState.value.homeDevices).hasSize(2)
    }

    @Test fun savesDeviceTriggerAndActions() {
        val vm = EditorViewModel(SavedStateHandle(), repo, { "a1" }, Optional.of(hub), settings)
        vm.onEvent(EditorEvent.Name("TV off at night"))
        vm.onEvent(EditorEvent.SetTrigger(Trigger.DeviceState(tv.id, "power", "on")))
        vm.onEvent(EditorEvent.AddAction(Action.SetDeviceValue(tv.id, "key", "VOLUME_DOWN"), 0))
        vm.onEvent(EditorEvent.AddAction(Action.RunScene("h/relax"), 5))
        vm.onEvent(EditorEvent.Save)
        val a = saved.single()
        assertThat(a.trigger).isEqualTo(Trigger.DeviceState(tv.id, "power", "on"))
        assertThat(a.actions.map { it.action }).containsExactly(Action.SetDeviceValue(tv.id, "key", "VOLUME_DOWN"), Action.RunScene("h/relax")).inOrder()
        // الحالة لم تُفقد بعد الحفظ (الأجهزة باقية)
        assertThat(vm.uiState.value.homeDevices).isNotEmpty()
    }

    @Test fun worksWithoutDevicesModuleAndReportsMissingTrigger() {
        val vm = EditorViewModel(SavedStateHandle(), repo, { "a1" }, Optional.empty(), settings)
        assertThat(vm.uiState.value.homeDevices).isEmpty()
        vm.onEvent(EditorEvent.Save)
        assertThat(vm.uiState.value.errors).containsExactly("trigger")
        assertThat(saved).isEmpty()
    }

    @Test fun replacesAStepInPlaceAndFollowsProMode() {
        val vm = EditorViewModel(SavedStateHandle(), repo, { "a1" }, Optional.of(hub), settings)
        assertThat(vm.uiState.value.pro).isFalse()
        vm.onEvent(EditorEvent.AddAction(Action.Vibrate(100), 0))
        vm.onEvent(EditorEvent.AddAction(Action.Speak("hi"), 0))
        vm.onEvent(EditorEvent.ReplaceAction(0, Action.Vibrate(500), 3))
        assertThat(vm.uiState.value.actions).containsExactly(ActionStep(Action.Vibrate(500), 3), ActionStep(Action.Speak("hi"))).inOrder()
        prefs.value = Settings(proMode = true)
        assertThat(vm.uiState.value.pro).isTrue()
    }

    @Test fun beaconSearchListsEachBeaconOnceStrongestFirst() {
        val vm = EditorViewModel(SavedStateHandle(), repo, { "a1" }, Optional.of(hub), settings)
        vm.onEvent(EditorEvent.ScanBeacons)
        val s = vm.uiState.value
        assertThat(s.scanningBeacons).isFalse()
        assertThat(s.beacons.map { it.id to it.rssi }).containsExactly("mac:AA" to -50, "ibeacon:x:1:1" to -70).inOrder()
        vm.onEvent(EditorEvent.Name("Home"))
        vm.onEvent(EditorEvent.SetTrigger(Trigger.BleProximity("mac:AA", near = true)))
        vm.onEvent(EditorEvent.AddAction(Action.RunScene("h/relax"), 0))
        vm.onEvent(EditorEvent.Save)
        assertThat(saved.single().trigger).isEqualTo(Trigger.BleProximity("mac:AA", near = true))
    }
}
