package com.mmlab.supercontroller.core.domain

import com.google.common.truth.Truth.assertThat
import com.mmlab.supercontroller.core.domain.sync.Remote
import com.mmlab.supercontroller.core.domain.sync.RemoteStore
import com.mmlab.supercontroller.core.domain.sync.SyncCodec
import com.mmlab.supercontroller.core.domain.sync.SyncConflict
import com.mmlab.supercontroller.core.domain.sync.SyncDoc
import com.mmlab.supercontroller.core.domain.sync.SyncEngine
import com.mmlab.supercontroller.core.domain.sync.SyncError
import com.mmlab.supercontroller.core.domain.sync.SyncField
import com.mmlab.supercontroller.core.domain.sync.SyncMerge
import com.mmlab.supercontroller.core.domain.sync.SyncOutcome
import com.mmlab.supercontroller.core.domain.sync.SyncRecord
import com.mmlab.supercontroller.core.domain.sync.SyncSection
import com.mmlab.supercontroller.core.domain.sync.SyncStateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/** Drive وهمي مشترك بين جهازين: يحاكي انقطاع الشبكة، والانقطاع أثناء الكتابة، وامتلاء التخزين، وسحب الإذن. */
private class FakeDrive : RemoteStore {
    val versions = mutableListOf<ByteArray>()
    var readError: SyncError? = null
    var writeError: SyncError? = null
    var writes = 0

    override suspend fun read(): Remote<ByteArray?> = readError?.let { Remote.Fail(it) } ?: Remote.Ok(versions.lastOrNull())

    override suspend fun write(bytes: ByteArray): Remote<Unit> {
        writeError?.let { return Remote.Fail(it) }
        writes++
        versions += bytes
        while (versions.size > 4) versions.removeAt(0)
        return Remote.Ok(Unit)
    }

    override suspend fun clear(): Remote<Unit> {
        versions.clear()
        return Remote.Ok(Unit)
    }
}

private class FakeSection(override val name: String = "automations") : SyncSection {
    val data = MutableStateFlow<Map<String, JsonObject>>(emptyMap())
    override val changes = data
    var writes = 0

    override suspend fun read() = data.value

    override suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>) {
        writes++
        data.value = after
    }
}

private class FakeState : SyncStateStore {
    var shadow: SyncDoc? = null
    val conflicts = mutableListOf<SyncConflict>()
    var last: Pair<Long, SyncError?>? = null

    override suspend fun shadow() = shadow
    override suspend fun saveShadow(doc: SyncDoc?) {
        shadow = doc
    }
    override suspend fun addConflicts(list: List<SyncConflict>) {
        conflicts += list
    }
    override suspend fun recordResult(atUtcMs: Long, error: SyncError?) {
        last = atUtcMs to error
    }
}

/** جهاز واحد: قسمه وحالته وساعته، على Drive مشترك. */
private class Phone(drive: FakeDrive) {
    var now = 1_000L
    val section = FakeSection()
    val state = FakeState()
    val engine = SyncEngine(setOf(section), drive, state) { now }

    fun put(id: String, vararg fields: Pair<String, String>) {
        val old = section.data.value[id] ?: JsonObject(emptyMap())
        section.data.value = section.data.value + (id to JsonObject(old + fields.associate { it.first to JsonPrimitive(it.second) }))
    }

    fun remove(id: String) {
        section.data.value = section.data.value - id
    }

    fun get(id: String, field: String) = (section.data.value[id]?.get(field) as? JsonPrimitive)?.content
}

/** BACKEND §10: دمج لكل حقل، والأحدث يفوز، وعلامات الحذف، والصيغة، والأخطاء دون فقد بيانات. */
class SyncTest {
    private val drive = FakeDrive()
    private val a = Phone(drive)
    private val b = Phone(drive)

    @Test fun firstSyncCopiesDataToTheSecondPhone() = runTest {
        a.put("x", "name" to "Car", "enabled" to "true")
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Done(0))
        assertThat(b.engine.sync()).isEqualTo(SyncOutcome.Done(0))
        assertThat(b.get("x", "name")).isEqualTo("Car")
        assertThat(a.state.last).isEqualTo(1_000L to null)
    }

    @Test fun differentFieldsMergeWithoutLoss() = runTest {
        a.put("x", "name" to "Car", "enabled" to "true")
        a.engine.sync()
        b.engine.sync()
        a.now = 2_000
        a.put("x", "name" to "My car")
        b.now = 3_000
        b.put("x", "enabled" to "false")
        a.engine.sync()
        assertThat(b.engine.sync()).isEqualTo(SyncOutcome.Done(0))
        a.engine.sync()
        listOf(a, b).forEach {
            assertThat(it.get("x", "name")).isEqualTo("My car")
            assertThat(it.get("x", "enabled")).isEqualTo("false")
        }
    }

    @Test fun sameFieldLatestWinsAndLoserIsKept() = runTest {
        a.put("x", "name" to "Car")
        a.engine.sync()
        b.engine.sync()
        a.now = 5_000
        a.put("x", "name" to "Newer")
        b.now = 4_000
        b.put("x", "name" to "Older")
        a.engine.sync()
        assertThat(b.engine.sync()).isEqualTo(SyncOutcome.Done(1))
        assertThat(b.get("x", "name")).isEqualTo("Newer")
        assertThat(b.state.conflicts.single().lost).isEqualTo(JsonPrimitive("Older"))
        assertThat(b.state.conflicts.single().keptAt).isEqualTo(5_000)
    }

    @Test fun deleteSpreadsAndTombstoneIsPurgedAfter30Days() = runTest {
        a.put("x", "name" to "Car")
        a.engine.sync()
        b.engine.sync()
        a.now = 2_000
        a.remove("x")
        a.engine.sync()
        b.now = 2_500
        b.engine.sync()
        assertThat(b.section.data.value).isEmpty()
        assertThat(b.state.shadow!!.sections["automations"]!!["x"]!!.deleted).isTrue()
        b.now = 2_000 + SyncMerge.TOMBSTONE_TTL_MS + 1
        b.engine.sync()
        assertThat(b.state.shadow!!.sections["automations"]).doesNotContainKey("x")
    }

    @Test fun editAfterDeleteKeepsTheUsersInput() = runTest {
        a.put("x", "name" to "Car")
        a.engine.sync()
        b.engine.sync()
        a.now = 2_000
        a.remove("x")
        a.engine.sync()
        b.now = 3_000
        b.put("x", "name" to "Still mine")
        b.engine.sync()
        a.engine.sync()
        assertThat(a.get("x", "name")).isEqualTo("Still mine")
    }

    @Test fun offlineChangesNothing() = runTest {
        a.put("x", "name" to "Car")
        drive.readError = SyncError.OFFLINE
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Failed(SyncError.OFFLINE))
        assertThat(a.state.shadow).isNull()
        assertThat(a.section.writes).isEqualTo(0)
        assertThat(a.state.last).isEqualTo(1_000L to SyncError.OFFLINE)
        drive.readError = null
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Done(0))
    }

    @Test fun droppedWriteAndFullStorageLoseNothingAndRetryWorks() = runTest {
        a.put("x", "name" to "Car")
        a.engine.sync()
        b.engine.sync()
        b.put("x", "name" to "Edited")
        b.now = 2_000
        listOf(SyncError.OFFLINE, SyncError.STORAGE_FULL).forEach { e ->
            drive.writeError = e
            assertThat(b.engine.sync()).isEqualTo(SyncOutcome.Failed(e))
            assertThat(b.get("x", "name")).isEqualTo("Edited")
        }
        drive.writeError = null
        b.engine.sync()
        a.engine.sync()
        assertThat(a.get("x", "name")).isEqualTo("Edited")
    }

    @Test fun revokedAccessStopsAndKeepsLocalData() = runTest {
        a.put("x", "name" to "Car")
        drive.readError = SyncError.REVOKED
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Failed(SyncError.REVOKED))
        assertThat(a.get("x", "name")).isEqualTo("Car")
    }

    @Test fun newerFormatAsksForUpdateWithoutWriting() = runTest {
        val newer = SyncCodec.encode(SyncDoc()).let { SyncCodec.decode(it) }
        assertThat(newer).isInstanceOf(SyncCodec.Decoded.Ok::class.java)
        drive.versions += gzip("""{"format":${SyncCodec.FORMAT + 1},"sections":{}}""")
        a.put("x", "name" to "Car")
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Failed(SyncError.NEEDS_UPDATE))
        assertThat(drive.writes).isEqualTo(0)
    }

    @Test fun corruptFileIsReplacedAndOlderCopiesStay() = runTest {
        drive.versions += byteArrayOf(1, 2, 3)
        a.put("x", "name" to "Car")
        assertThat(a.engine.sync()).isEqualTo(SyncOutcome.Done(0))
        assertThat(drive.versions).hasSize(2)
        assertThat(SyncCodec.decode(byteArrayOf(1, 2, 3))).isEqualTo(SyncCodec.Decoded.Invalid)
        assertThat(SyncCodec.decode(gzip("not json"))).isEqualTo(SyncCodec.Decoded.Invalid)
    }

    @Test fun noChangesMeansNoWrite() = runTest {
        a.put("x", "name" to "Car")
        a.engine.sync()
        a.now = 9_000
        a.engine.sync()
        assertThat(drive.writes).isEqualTo(1)
        assertThat(a.section.writes).isEqualTo(0)
    }

    @Test fun missingSectionIsLeftAlone() {
        val shadow = SyncDoc(sections = mapOf("devices" to mapOf("d" to SyncRecord(mapOf("n" to SyncField(JsonPrimitive("x"), 1))))))
        val tracked = SyncMerge.track(mapOf("automations" to emptyMap()), shadow, 5)
        assertThat(tracked.sections["devices"]).isEqualTo(shadow.sections["devices"])
        val obj = buildJsonObject { put("n", "y") }
        val changed = SyncMerge.track(mapOf("devices" to mapOf("d" to obj)), shadow, 7)
        assertThat(changed.sections["devices"]!!["d"]!!.fields["n"]).isEqualTo(SyncField(JsonPrimitive("y"), 7))
    }

    private fun gzip(text: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return out.toByteArray()
    }
}
