package com.mmlab.supercontroller.core.automation

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.ActionResult
import com.mmlab.supercontroller.core.domain.automation.HttpMethod
import com.mmlab.supercontroller.core.domain.automation.RunReason
import com.sun.net.httpserver.HttpServer
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Webhook عبر HTTP على الشبكة المحلية فقط، وبلا تتبّع لإعادة التوجيه. */
class WebhookClientTest {
    private var lan = true
    private val client = WebhookClient(Dispatchers.Unconfined) { lan }
    private lateinit var server: HttpServer
    private lateinit var base: String
    private val hits = AtomicInteger()
    private val redirectedHits = AtomicInteger()
    private var lastBody = ""

    @Before fun start() {
        // عنوان خاص حقيقي لهذا الجهاز (10.x أو 172.16-31.x أو 192.168.x)
        val lan = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        assumeTrue("لا عنوان شبكة محلية في هذه البيئة", lan != null)
        server = HttpServer.create(InetSocketAddress(lan, 0), 0)
        server.createContext("/hook") { ex ->
            hits.incrementAndGet()
            lastBody = ex.requestBody.readBytes().decodeToString()
            ex.sendResponseHeaders(204, -1)
            ex.close()
        }
        server.createContext("/moved") { ex ->
            ex.responseHeaders.add("Location", "$base/target")
            ex.sendResponseHeaders(302, -1)
            ex.close()
        }
        server.createContext("/target") { ex ->
            redirectedHits.incrementAndGet()
            ex.sendResponseHeaders(200, -1)
            ex.close()
        }
        server.start()
        base = "http://${lan!!.hostAddress}:${server.address.port}"
    }

    @After fun stop() {
        if (::server.isInitialized) server.stop(0)
    }

    @Test fun lanHttpIsDelivered() = runBlocking {
        val r = client.send(Action.Webhook(HttpMethod.POST, "$base/hook", mapOf("Content-Type" to "application/json"), """{"on":true}"""))
        assertThat(r).isEqualTo(ActionResult.Done)
        assertThat(hits.get()).isEqualTo(1)
        assertThat(lastBody).isEqualTo("""{"on":true}""")
    }

    @Test fun lanNeedsLocalNetworkPermission() = runBlocking {
        lan = false
        assertThat(client.send(Action.Webhook(HttpMethod.GET, "$base/hook"))).isEqualTo(ActionResult.Failed(RunReason.PERMISSION_MISSING))
        assertThat(hits.get()).isEqualTo(0)
    }

    @Test fun redirectsAreNotFollowed() = runBlocking {
        val r = client.send(Action.Webhook(HttpMethod.GET, "$base/moved"))
        assertThat(r).isEqualTo(ActionResult.Failed(RunReason.NETWORK))
        assertThat(redirectedHits.get()).isEqualTo(0)
    }

    @Test fun publicHttpIsRefusedBeforeConnecting() = runBlocking {
        assertThat(client.send(Action.Webhook(HttpMethod.GET, "http://8.8.8.8/x"))).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
        assertThat(client.send(Action.Webhook(HttpMethod.GET, "http://127.0.0.1/x"))).isEqualTo(ActionResult.Failed(RunReason.URL_NOT_ALLOWED))
    }
}
