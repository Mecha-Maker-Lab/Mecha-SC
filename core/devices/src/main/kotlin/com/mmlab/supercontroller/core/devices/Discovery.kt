package com.mmlab.supercontroller.core.devices

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.mmlab.supercontroller.core.domain.devices.Platform
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * «ابحث عن الأجهزة»: بحث واحد يجمع mDNS (Hue، Home Assistant، وسطاء MQTT، Android TV، Fire TV) وSSDP (Roku، Hue، Samsung، LG)
 * ومسح منافذ الشبكة الفرعية، ويُصدر كل جهاز يظهر. يتوقف بانتهاء جمع الـ Flow.
 */
@Singleton
class Discovery @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val io: CoroutineDispatcher) {
    fun scan(): Flow<Found> = (NSD_TYPES.map { (type, platform) -> nsd(type, platform) } + ssdp() + subnet()).merge()

    /** مسح منافذ معروفة في الشبكة الفرعية على Wi-Fi أو Ethernet فقط، بتوازٍ محدود ومهلة قصيرة. */
    private fun subnet(): Flow<Found> = channelFlow {
        val (address, prefix) = localIpv4() ?: return@channelFlow
        val gate = Semaphore(PARALLEL)
        Subnet.hosts(address, prefix).forEach { host ->
            Subnet.PORTS.forEach { (port, target) ->
                launch(io) { gate.withPermit { if (open(host, port)) send(Found(target.first, target.second, host, port)) } }
            }
        }
    }

    private fun localIpv4(): Pair<ByteArray, Int>? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val net = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(net) ?: return null
        val home = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val la = cm.getLinkProperties(net)?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        return if (home && la != null) la.address.address to la.prefixLength else null
    }

    private fun open(host: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS) }
        true
    } catch (_: IOException) {
        false
    }

    private fun nsd(type: String, platform: Platform): Flow<Found> = callbackFlow {
        val nsd = context.getSystemService(NsdManager::class.java) ?: run {
            close()
            return@callbackFlow
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(
                    info,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, code: Int) = Unit

                        override fun onServiceResolved(i: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = i.host?.hostAddress ?: return
                            trySend(Found(platform, i.serviceName, host, i.port))
                        }
                    },
                )
            }

            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) {
                close()
            }

            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
        }
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { close() }
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }

    private fun ssdp(): Flow<Found> = flow {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        val lock = wifi?.createMulticastLock("sc-ssdp")?.apply { setReferenceCounted(false) }
        runCatching { lock?.acquire() }
        try {
            DatagramSocket().use { s ->
                s.soTimeout = RECEIVE_TIMEOUT_MS
                val req = SsdpParse.SEARCH.toByteArray()
                s.send(DatagramPacket(req, req.size, InetAddress.getByName(SSDP_ADDRESS), SSDP_PORT))
                val buf = ByteArray(BUFFER)
                val seen = mutableSetOf<String>()
                val end = System.currentTimeMillis() + WINDOW_MS
                while (System.currentTimeMillis() < end && currentCoroutineContext().isActive) {
                    val p = DatagramPacket(buf, buf.size)
                    // انتهاء مهلة الاستقبال يعني لا رد الآن: نكمل حتى نهاية النافذة
                    val received = try {
                        s.receive(p)
                        true
                    } catch (_: SocketTimeoutException) {
                        false
                    }
                    val found = if (received) SsdpParse.parse(String(p.data, 0, p.length), p.address.hostAddress.orEmpty()) else null
                    if (found != null && seen.add("${found.platform}:${found.host}")) emit(found)
                }
            }
        } finally {
            runCatching { lock?.release() }
        }
    }.flowOn(io)

    private companion object {
        const val SSDP_ADDRESS = "239.255.255.250"
        const val SSDP_PORT = 1900
        const val RECEIVE_TIMEOUT_MS = 500
        const val WINDOW_MS = 4_000L
        const val BUFFER = 4096
        const val PARALLEL = 64
        const val CONNECT_TIMEOUT_MS = 250
        val NSD_TYPES = listOf(
            "_hue._tcp." to Platform.HUE,
            "_home-assistant._tcp." to Platform.HOME_ASSISTANT,
            "_mqtt._tcp." to Platform.MQTT,
            "_androidtvremote2._tcp." to Platform.ANDROID_TV,
            "_amzn-wplay._tcp." to Platform.FIRE_TV,
        )
    }
}

/** تحليل ردود SSDP (دالة خالصة تُختبر وحدها). */
object SsdpParse {
    const val SEARCH = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n"

    fun parse(response: String, from: String): Found? {
        val headers = response.lines().drop(1).mapNotNull { line ->
            val i = line.indexOf(':')
            if (i <= 0) null else line.substring(0, i).trim().lowercase() to line.substring(i + 1).trim()
        }.toMap()
        val host = headers["location"]?.let { runCatching { URI(it).host }.getOrNull() } ?: from
        val st = headers["st"].orEmpty() + " " + headers["usn"].orEmpty()
        val server = headers["server"].orEmpty()
        return when {
            st.contains("roku:ecp", true) -> Found(Platform.ROKU, "Roku", host, RokuConnector.PORT)
            server.contains("IpBridge", true) || headers.containsKey("hue-bridgeid") -> Found(Platform.HUE, "Hue Bridge", host)
            st.contains("samsung.com:device:RemoteControlReceiver", true) -> Found(Platform.SAMSUNG_TV, "Samsung TV", host)
            st.contains("lge-com:service:webos-second-screen", true) || server.contains("WebOS", true) -> Found(Platform.LG_WEBOS, "LG TV", host)
            else -> null
        }
    }
}
