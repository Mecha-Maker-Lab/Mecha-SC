package com.mmlab.supercontroller.core.sync

import com.mmlab.supercontroller.core.domain.automation.Clock
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.sync.Remote
import com.mmlab.supercontroller.core.domain.sync.RemoteStore
import com.mmlab.supercontroller.core.domain.sync.SyncError
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** رد HTTP بسيط. */
class HttpReply(val code: Int, val body: ByteArray)

/** طبقة HTTP (تُستبدل في الاختبارات بـ Drive وهمي). ترمي IOException عند انقطاع الاتصال. */
interface DriveHttp {
    suspend fun send(method: String, url: String, token: String, body: ByteArray? = null, contentType: String? = null): HttpReply
}

/** نتيجة طلب رمز الوصول. */
sealed interface TokenResult {
    data class Token(val value: String) : TokenResult
    data object NeedsUser : TokenResult
    data object Offline : TokenResult
}

/** مصدر رمز وصول Drive (نطاق drive.appdata وحده). */
interface TokenSource {
    suspend fun token(): TokenResult
    suspend fun invalidate(token: String)
}

/**
 * Google Drive REST v3 على مجلد بيانات التطبيق المخفي (appDataFolder). كل كتابة ملف جديد كامل
 * باسم يحمل الوقت (ذرّي: يظهر كاملًا أو لا يظهر)، ثم تُحذف النسخ الأقدم من آخر 4 (الحالية + 3 سابقة).
 */
@Singleton
class DriveRemoteStore @Inject constructor(private val http: DriveHttp, private val tokens: TokenSource, private val clock: Clock) : RemoteStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): Remote<ByteArray?> = call { t ->
        val newest = list(t).firstOrNull() ?: return@call null
        ok(http.send("GET", "$FILES/${newest.id}?alt=media", t)).body
    }

    override suspend fun write(bytes: ByteArray): Remote<Unit> = call { t ->
        val name = "%s%013d%s".format(PREFIX, clock.nowUtcMs(), SUFFIX)
        val meta = """{"name":"$name","parents":["appDataFolder"]}"""
        val boundary = "sc${clock.nowUtcMs()}"
        val body = buildMultipart(boundary, meta, bytes)
        ok(http.send("POST", "$UPLOAD?uploadType=multipart&fields=id", t, body, "multipart/related; boundary=$boundary"))
        // تنظيف النسخ الزائدة: فشله لا يفسد شيئًا (يُعاد في الكتابة التالية)
        list(t).drop(KEEP).forEach { runCatching { http.send("DELETE", "$FILES/${it.id}", t) } }
    }

    override suspend fun clear(): Remote<Unit> = call { t ->
        list(t).forEach { ok(http.send("DELETE", "$FILES/${it.id}", t), allowMissing = true) }
    }

    private data class DriveFile(val id: String, val name: String)

    /** ملفات المزامنة من الأحدث للأقدم (الاسم يحمل الوقت بخانات ثابتة). */
    private suspend fun list(t: String): List<DriveFile> {
        val q = URLEncoder.encode("name contains '$PREFIX' and trashed = false", "UTF-8")
        val reply = ok(http.send("GET", "$FILES?spaces=appDataFolder&pageSize=100&fields=files(id,name)&q=$q", t))
        val files = json.parseToJsonElement(reply.body.decodeToString()).jsonObject["files"] as? JsonArray ?: return emptyList()
        return files.mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val name = (o["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            if (name.startsWith(PREFIX) && name.endsWith(SUFFIX)) DriveFile(id, name) else null
        }.sortedByDescending { it.name }
    }

    private class Http(val error: SyncError) : Exception()

    private fun ok(r: HttpReply, allowMissing: Boolean = false): HttpReply {
        if (r.code in OK || (allowMissing && r.code == NOT_FOUND)) return r
        val text = r.body.decodeToString()
        throw Http(
            when {
                r.code == UNAUTHORIZED -> SyncError.REVOKED
                r.code == FORBIDDEN && "storageQuotaExceeded" in text -> SyncError.STORAGE_FULL
                r.code == FORBIDDEN && ("rateLimitExceeded" in text || "userRateLimitExceeded" in text) -> SyncError.FAILED
                r.code == FORBIDDEN -> SyncError.REVOKED
                else -> SyncError.FAILED
            },
        )
    }

    /** ينفذ مع رمز وصول؛ رمز منتهٍ يُبطل ويُعاد مرة واحدة قبل اعتبار الإذن مسحوبًا. */
    private suspend fun <T> call(block: suspend (String) -> T): Remote<T> {
        var refreshed = false
        while (true) {
            val token = when (val r = tokens.token()) {
                is TokenResult.Token -> r.value
                TokenResult.NeedsUser -> return Remote.Fail(SyncError.REVOKED)
                TokenResult.Offline -> return Remote.Fail(SyncError.OFFLINE)
            }
            val result = attempt(token, block)
            if (result !is Remote.Fail || result.error != SyncError.REVOKED || refreshed) return result
            refreshed = true
            tokens.invalidate(token)
        }
    }

    private suspend fun <T> attempt(token: String, block: suspend (String) -> T): Remote<T> = try {
        Remote.Ok(block(token))
    } catch (e: Http) {
        Remote.Fail(e.error)
    } catch (_: IOException) {
        Remote.Fail(SyncError.OFFLINE)
    } catch (_: kotlinx.serialization.SerializationException) {
        Remote.Fail(SyncError.FAILED)
    }

    private fun buildMultipart(boundary: String, meta: String, data: ByteArray): ByteArray {
        val head = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/gzip\r\n\r\n"
        return head.toByteArray() + data + "\r\n--$boundary--\r\n".toByteArray()
    }

    companion object {
        const val PREFIX = "sc-sync-"
        const val SUFFIX = ".json.gz"

        /** الحالية + 3 سابقة. */
        const val KEEP = 4
        private const val FILES = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        private val OK = 200..299
        private const val UNAUTHORIZED = 401
        private const val FORBIDDEN = 403
        private const val NOT_FOUND = 404
    }
}

/** HTTP الحقيقي (بلا تثبيت شهادات Google حسب التوصية). */
class UrlConnectionHttp @Inject constructor(@IoDispatcher private val io: CoroutineDispatcher) : DriveHttp {
    override suspend fun send(method: String, url: String, token: String, body: ByteArray?, contentType: String?): HttpReply = withContext(io) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = TIMEOUT
            c.readTimeout = TIMEOUT
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType)
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            HttpReply(code, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            c.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT = 20_000
    }
}
