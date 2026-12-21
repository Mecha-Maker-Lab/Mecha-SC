package com.mmlab.supercontroller.core.devices

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** مسح الشبكة الفرعية: /24 كحد أقصى، دون عنوان الهاتف، وعناوين خاصة فقط. */
class SubnetTest {
    private fun ip(vararg b: Int) = ByteArray(4) { b[it].toByte() }

    @Test fun homeNetworkListsEveryHostButThePhone() {
        val hosts = Subnet.hosts(ip(192, 168, 1, 10), 24)
        assertThat(hosts).hasSize(253)
        assertThat(hosts.first()).isEqualTo("192.168.1.1")
        assertThat(hosts.last()).isEqualTo("192.168.1.254")
        assertThat(hosts).doesNotContain("192.168.1.10")
    }

    @Test fun largeNetworksAreCappedToTheirOwn24() {
        val hosts = Subnet.hosts(ip(10, 20, 30, 40), 16)
        assertThat(hosts).hasSize(253)
        assertThat(hosts.all { it.startsWith("10.20.30.") }).isTrue()
    }

    @Test fun smallNetworksStaySmall() {
        assertThat(Subnet.hosts(ip(172, 16, 0, 5), 30)).containsExactly("172.16.0.6")
    }

    @Test fun publicOrInvalidAddressesAreNeverScanned() {
        assertThat(Subnet.hosts(ip(8, 8, 8, 8), 24)).isEmpty()
        assertThat(Subnet.hosts(ip(172, 32, 0, 1), 24)).isEmpty()
        assertThat(Subnet.hosts(ByteArray(16), 64)).isEmpty()
    }
}
