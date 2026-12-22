package com.mmlab.supercontroller.core.devices.hid

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.devices.DevicesStore
import com.mmlab.supercontroller.core.devices.LinkResult
import com.mmlab.supercontroller.core.devices.Paired
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.mmlab.supercontroller.core.domain.devices.DeviceKind
import com.mmlab.supercontroller.core.domain.devices.TvKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** تقارير HID (لوحة مفاتيح وفأرة ووسائط) وموصّل الكمبيوتر باتصال وهمي. */
@RunWith(RobolectricTestRunner::class)
class HidTest {
    private fun bytes(r: HidReport) = r.data.map { it.toInt() and 0xFF }

    @Test fun descriptorCollectionsAreBalanced() {
        val d = Hid.DESCRIPTOR.map { it.toInt() and 0xFF }
        // أربع مجموعات تطبيق ومجموعة فيزيائية للفأرة، وكل واحدة تُغلق
        assertThat(d.count { it == 0xA1 }).isEqualTo(5)
        assertThat(d.count { it == 0xC0 }).isEqualTo(5)
        assertThat(d.last()).isEqualTo(0xC0)
    }

    @Test fun typesLatinTextWithShiftAndRelease() {
        val r = Hid.reports(PcCommand.Type("Hi!"))
        assertThat(r).hasSize(6)
        assertThat(r.all { it.id == Hid.KEYBOARD }).isTrue()
        assertThat(bytes(r[0])).containsExactly(Hid.SHIFT, 0, 0x0B, 0, 0, 0, 0, 0).inOrder()
        assertThat(bytes(r[1])).containsExactly(0, 0, 0, 0, 0, 0, 0, 0).inOrder()
        assertThat(bytes(r[2])[2]).isEqualTo(0x0C)
        assertThat(bytes(r[4])).containsExactly(Hid.SHIFT, 0, 0x1E, 0, 0, 0, 0, 0).inOrder()
        assertThat(Hid.keyOf(')')).isEqualTo(0x27 to Hid.SHIFT)
        assertThat(Hid.keyOf('?')).isEqualTo(0x38 to Hid.SHIFT)
    }

    @Test fun nonLatinLettersAreDetectedAndSkipped() {
        assertThat(Hid.unsupported("Hi مرحبا é")).containsExactly('م', 'ر', 'ح', 'ب', 'ا', 'é')
        assertThat(Hid.reports(PcCommand.Type("مرحبا"))).isEmpty()
        assertThat(Hid.unsupported("abc 123 ;-)")).isEmpty()
    }

    @Test fun mouseMovesAreSplitAndClicksRelease() {
        val moves = Hid.reports(PcCommand.Move(300, -40))
        assertThat(moves.all { it.id == Hid.MOUSE }).isTrue()
        assertThat(moves.sumOf { it.data[1].toInt() }).isEqualTo(300)
        assertThat(moves.sumOf { it.data[2].toInt() }).isEqualTo(-40)
        assertThat(moves.all { it.data[1].toInt() in -127..127 }).isTrue()
        val click = Hid.reports(PcCommand.Click(MouseButton.RIGHT))
        assertThat(click.map { it.data[0].toInt() }).containsExactly(2, 0).inOrder()
        assertThat(Hid.reports(PcCommand.Scroll(500)).single().data[3].toInt()).isEqualTo(127)
    }

    @Test fun mediaAndShortcuts() {
        val m = Hid.reports(PcCommand.Media(MediaKey.VOLUME_UP))
        assertThat(m.first().id).isEqualTo(Hid.CONSUMER)
        assertThat(bytes(m.first())).containsExactly(0xE9, 0).inOrder()
        assertThat(bytes(m.last())).containsExactly(0, 0).inOrder()
        val copy = Hid.reports(PcCommand.Shortcut(PcShortcut.COPY)).first()
        assertThat(bytes(copy).take(3)).containsExactly(Hid.CTRL, 0, 0x06).inOrder()
    }

    // اتصال وهمي يسجّل الأوامر
    private class FakeLink(connected: Boolean) : HidLink {
        override val state = MutableStateFlow<HidState>(if (connected) HidState.Connected("AA:BB:CC:DD:EE:FF") else HidState.Ready)
        val sent = mutableListOf<PcCommand>()
        var disconnected = false
        override suspend fun ensure(address: String) = state.value == HidState.Connected(address)
        override fun disconnect() {
            disconnected = true
        }
        override fun send(command: PcCommand) = sent.add(command)
    }

    @Test fun connectorAddsAndSendsAutomationKeys() = runBlocking {
        val link = FakeLink(connected = true)
        val pc = PcConnector(link, DevicesStore(RuntimeEnvironment.getApplication()))
        val r = pc.add("aa:bb:cc:dd:ee:ff", "Laptop") as LinkResult.Ready
        assertThat(r.remotes.single().kind).isEqualTo(DeviceKind.COMPUTER)
        assertThat(pc.list(r.link, null).single().on).isTrue()
        val p = Paired(r.link.id, PcConnector.REMOTE_ID, "Laptop", DeviceKind.COMPUTER)
        assertThat(pc.setValue(r.link, null, p, TvKey.ATTRIBUTE, "VOLUME_UP")).isEqualTo(ActionResult.Done)
        assertThat(pc.setValue(r.link, null, p, PcConnector.ATTR_SHORTCUT, "COPY")).isEqualTo(ActionResult.Done)
        assertThat(pc.setValue(r.link, null, p, PcConnector.ATTR_TEXT, "hello")).isEqualTo(ActionResult.Done)
        assertThat(link.sent).containsExactly(PcCommand.Media(MediaKey.VOLUME_UP), PcCommand.Shortcut(PcShortcut.COPY), PcCommand.Type("hello")).inOrder()
        assertThat(pc.setValue(r.link, null, p, TvKey.ATTRIBUTE, "POWER")).isEqualTo(ActionResult.Failed(RunReason.UNKNOWN))
        assertThat(pc.power(r.link, null, p, false)).isEqualTo(ActionResult.Done)
        assertThat(link.disconnected).isTrue()
        assertThat(pc.add("bad", "x")).isEqualTo(LinkResult.Invalid)
    }

    @Test fun unreachableComputerFailsClearly() = runBlocking {
        val pc = PcConnector(FakeLink(connected = false), DevicesStore(RuntimeEnvironment.getApplication()))
        val r = pc.add("AA:BB:CC:DD:EE:FF", "Desk") as LinkResult.Ready
        val p = Paired(r.link.id, PcConnector.REMOTE_ID, "Desk", DeviceKind.COMPUTER)
        assertThat(pc.setValue(r.link, null, p, TvKey.ATTRIBUTE, "OK")).isEqualTo(ActionResult.Failed(RunReason.DEVICE_UNREACHABLE))
        assertThat(pc.power(r.link, null, p, true)).isEqualTo(ActionResult.Failed(RunReason.DEVICE_UNREACHABLE))
    }
}
