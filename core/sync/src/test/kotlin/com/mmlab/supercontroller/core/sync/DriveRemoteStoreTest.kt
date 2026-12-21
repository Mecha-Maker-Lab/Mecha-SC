package com.mmlab.supercontroller.core.sync

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.sync.Remote
import com.mmlab.supercontroller.core.domain.sync.SyncError
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Drive وهمي على مستوى HTTP: الملفات في مجلد بيانات التطبيق، مع أعطال قابلة للحقن. */
private class FakeDriveHttp : DriveHttp {
    val files = linkedMapOf<String, Pair<String, ByteArray>>()
    var next = 0
    var fail: ((String, String) -> HttpReply?)? = null
    var offline = false
    val tokens = mutableListOf<String>()

    override suspend fun send(method: String, url: String, token: String, body: ByteArray?, contentType: String?): HttpReply {
        if (offline) throw IOException("offline")
        tokens += token
        fail?.invoke(method, url)?.let { return it }
        val id = url.substringAfter("/files/", "").substringBefore('?')
        return when {
            method == "GET" && id.isEmpty() -> {
                val list = files.entries.joinToString(",") { """{"id":"${it.key}","name":"${it.value.first}"}""" }
                HttpReply(200, """{"files":[$list]}""".toByteArray())
            }

            method == "GET" -> files[id]?.let { HttpReply(200, it.second) } ?: HttpReply(404, ByteArray(0))

            method == "DELETE" -> if (files.remove(id) != null) HttpReply(204, ByteArray(0)) else HttpReply(404, ByteArray(0))

            else -> {
                val text = body!!.decodeToString()
                val name = Regex("\"name\":\"([^\"]+)\"").find(text)!!.groupValues[1]
                val data = text.substringAfter("application/gzip\r\n\r\n").substringBefore("\r\n--")
                files["f${next++}"] = name to data.toByteArray()
                HttpReply(200, """{"id":"x"}""".toByteArray())
            }
        }
    }
}

private class FakeTokens : TokenSource {
    var result: TokenResult = TokenResult.Token("t1")
    val invalidated = mutableListOf<String>()
    override suspend fun token() = result
    override suspend fun invalidate(token: String) {
        invalidated += token
        result = TokenResult.Token("t2")
    }
}

/** BACKEND §10: آخر نسخة + 3 سابقة، وكتابة ذرّية، وأخطاء الشبكة والإذن والمساحة. */
class DriveRemoteStoreTest {
    private val http = FakeDriveHttp()
    private val tokens = FakeTokens()
    private var now = 1_000L
    private val drive = DriveRemoteStore(http, tokens) { now }

    @Test fun keepsLatestPlusThreePreviousAndReadsNewest() = runTest {
        assertThat(drive.read()).isEqualTo(Remote.Ok(null))
        repeat(6) { i ->
            now += 1_000
            assertThat(drive.write("v$i".toByteArray())).isEqualTo(Remote.Ok(Unit))
        }
        assertThat(http.files).hasSize(DriveRemoteStore.KEEP)
        assertThat((drive.read() as Remote.Ok).value!!.decodeToString()).isEqualTo("v5")
        assertThat(http.files.values.map { it.first }.all { it.startsWith(DriveRemoteStore.PREFIX) }).isTrue()
    }

    @Test fun clearDeletesEveryCopy() = runTest {
        drive.write("a".toByteArray())
        now += 1
        drive.write("b".toByteArray())
        assertThat(drive.clear()).isEqualTo(Remote.Ok(Unit))
        assertThat(http.files).isEmpty()
    }

    @Test fun expiredTokenIsRefreshedOnce() = runTest {
        http.fail = { _, _ -> if (http.tokens.last() == "t1") HttpReply(401, ByteArray(0)) else null }
        assertThat(drive.read()).isEqualTo(Remote.Ok(null))
        assertThat(tokens.invalidated).containsExactly("t1")
    }

    @Test fun errorsMapToClearStates() = runTest {
        http.offline = true
        assertThat(drive.read()).isEqualTo(Remote.Fail(SyncError.OFFLINE))
        http.offline = false
        http.fail = { m, _ -> if (m == "POST") HttpReply(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""".toByteArray()) else null }
        assertThat(drive.write("x".toByteArray())).isEqualTo(Remote.Fail(SyncError.STORAGE_FULL))
        assertThat(http.files).isEmpty()
        http.fail = { _, _ -> HttpReply(401, ByteArray(0)) }
        assertThat(drive.read()).isEqualTo(Remote.Fail(SyncError.REVOKED))
        http.fail = { _, _ -> HttpReply(503, ByteArray(0)) }
        assertThat(drive.read()).isEqualTo(Remote.Fail(SyncError.FAILED))
        http.fail = null
        tokens.result = TokenResult.NeedsUser
        assertThat(drive.read()).isEqualTo(Remote.Fail(SyncError.REVOKED))
        tokens.result = TokenResult.Offline
        assertThat(drive.write("x".toByteArray())).isEqualTo(Remote.Fail(SyncError.OFFLINE))
    }

    @Test fun droppedConnectionMidUploadLeavesNoPartialFile() = runTest {
        drive.write("good".toByteArray())
        http.fail = { m, _ -> if (m == "POST") throw IOException("reset") else null }
        now += 1
        assertThat(drive.write("new".toByteArray())).isEqualTo(Remote.Fail(SyncError.OFFLINE))
        http.fail = null
        assertThat((drive.read() as Remote.Ok).value!!.decodeToString()).isEqualTo("good")
    }
}
