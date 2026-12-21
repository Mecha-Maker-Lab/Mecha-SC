package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import com.mmlab.supercontroller.core.domain.automation.UrlPolicy.Result
import org.junit.Test

/** §3.20: HTTP المحلي فقط؛ العناوين العامة مرفوضة. */
class UrlPolicyTest {
    private fun allowed(u: String) = UrlPolicy.check(u) == Result.Allowed

    @Test fun httpsAnywhere() {
        assertThat(allowed("https://example.com/hook")).isTrue()
        assertThat(allowed("wss://example.com/ws")).isTrue()
    }

    @Test fun httpOnlyForLanAddresses() {
        listOf(
            "http://192.168.1.10/api", "http://10.0.0.5:8123", "http://172.16.0.1", "http://172.31.255.255",
            "http://169.254.10.10", "http://hue-bridge.local/api", "ws://homeassistant.local:8123/api/websocket",
            "http://[fe80::1%25wlan0]/", "http://[fd12:3456::1]:8080/",
        ).forEach { assertWithMessage(it).that(allowed(it)).isTrue() }
    }

    @Test fun httpRejectedForPublicOrAmbiguousHosts() {
        listOf(
            "http://example.com", "http://8.8.8.8", "http://172.32.0.1", "http://192.169.1.1", "http://127.0.0.1",
            "http://localhost", "http://[2001:db8::1]/", "http://10.0.0", "http://10.0.0.256", "http://local",
            "http://evil.local.example.com",
        ).forEach { assertWithMessage(it).that(allowed(it)).isFalse() }
    }

    @Test fun malformedAndDangerousRejected() {
        assertThat(UrlPolicy.check("ftp://192.168.1.1")).isEqualTo(Result.Rejected("scheme"))
        assertThat(UrlPolicy.check("not a url")).isInstanceOf(Result.Rejected::class.java)
        assertThat(UrlPolicy.check("https://user:pass@example.com")).isEqualTo(Result.Rejected("credentials_in_url"))
        assertThat(UrlPolicy.check("https://" + "a".repeat(3000))).isEqualTo(Result.Rejected("too_long"))
        assertThat(UrlPolicy.check("javascript:alert(1)")).isInstanceOf(Result.Rejected::class.java)
        assertThat(UrlPolicy.check("/relative")).isEqualTo(Result.Rejected("no_scheme"))
    }

    @Test fun resolvedAddressCheck() {
        assertThat(UrlPolicy.isLocalAddress(byteArrayOf(192.toByte(), 168.toByte(), 0, 2))).isTrue()
        assertThat(UrlPolicy.isLocalAddress(byteArrayOf(8, 8, 8, 8))).isFalse()
        val ula = ByteArray(16).also { it[0] = 0xFD.toByte() }
        val global = ByteArray(16).also {
            it[0] = 0x20
            it[1] = 0x01
        }
        val linkLocal = ByteArray(16).also {
            it[0] = 0xFE.toByte()
            it[1] = 0x80.toByte()
        }
        assertThat(UrlPolicy.isLocalAddress(ula)).isTrue()
        assertThat(UrlPolicy.isLocalAddress(linkLocal)).isTrue()
        assertThat(UrlPolicy.isLocalAddress(global)).isFalse()
        assertThat(UrlPolicy.isLocalAddress(ByteArray(3))).isFalse()
    }
}
