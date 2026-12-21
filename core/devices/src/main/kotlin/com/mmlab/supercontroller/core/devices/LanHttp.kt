package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.automation.UrlPolicy
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** نتيجة طلب HTTP: رمز الحالة والنص، أو سبب الفشل. */
sealed interface HttpResult {
    data class Ok(val code: Int, val body: String) : HttpResult
    data object NotAllowed : HttpResult
    data object Unreachable : HttpResult
}

/**
 * طلبات HTTP للأجهزة: HTTPS لأي عنوان، وHTTP للعناوين المحلية فقط (بعد حل الاسم أيضًا).
 * لا تتبّع لإعادة التوجيه، ومهلة قصيرة، وحد لحجم الرد.
 */
@Singleton
class LanHttp @Inject constructor(@IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun request(method: String, url: String, headers: Map<String, String> = emptyMap(), body: String? = null): HttpResult = withContext(io) {
        if (UrlPolicy.check(url) !is UrlPolicy.Result.Allowed) return@withContext HttpResult.NotAllowed
        val u = runCatching { URL(url.trim()) }.getOrNull() ?: return@withContext HttpResult.NotAllowed
        if (u.protocol.equals("http", true)) {
            val resolved = runCatching { InetAddress.getAllByName(u.host) }.getOrNull() ?: return@withContext HttpResult.Unreachable
            if (!resolved.all { UrlPolicy.isLocalAddress(it.address) }) return@withContext HttpResult.NotAllowed
        }
        runCatching {
            val c = u.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = TIMEOUT_MS
                c.readTimeout = TIMEOUT_MS
                c.requestMethod = method
                c.setRequestProperty("User-Agent", "SuperController")
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = c.responseCode
                val stream = if (code in OK) c.inputStream else c.errorStream
                val text = stream?.use { s -> s.readBounded(MAX_BYTES).decodeToString() }.orEmpty()
                HttpResult.Ok(code, text)
            } finally {
                c.disconnect()
            }
        }.getOrElse { HttpResult.Unreachable }
    }

    private companion object {
        const val TIMEOUT_MS = 6_000
        const val MAX_BYTES = 2 * 1024 * 1024
        val OK = 200..299
    }
}

/** قراءة بحد أقصى (readNBytes غير متاحة قبل Android 13). */
internal fun java.io.InputStream.readBounded(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(READ_CHUNK)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

private const val READ_CHUNK = 8 * 1024
