package com.mmlab.supercontroller.core.domain.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** نتيجة الدمج: الوثيقة المدموجة والقيم الخاسرة. */
data class Merged(val doc: SyncDoc, val conflicts: List<SyncConflict>)

/** منطق المزامنة الخالص: تتبّع التغييرات لكل حقل، والدمج، وتنظيف علامات الحذف. */
object SyncMerge {
    /** علامات الحذف تبقى 30 يومًا لتراها كل الأجهزة، ثم تُحذف. */
    const val TOMBSTONE_TTL_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * يحوّل حالة الهاتف الحالية إلى وثيقة: الحقل الذي لم يتغير عن آخر نسخة يحتفظ بوقته،
     * والمتغير يأخذ الوقت الحالي، والسجل المختفي يصير علامة حذف. القسم الغائب (وحدة غير موجودة) يبقى كما هو.
     */
    fun track(current: Map<String, Map<String, JsonObject>>, shadow: SyncDoc, now: Long): SyncDoc {
        val sections = shadow.sections.toMutableMap()
        current.forEach { (name, records) ->
            val old = shadow.sections[name].orEmpty()
            sections[name] = (old.keys + records.keys).associateWith { id -> trackRecord(old[id], records[id], now) }
        }
        return SyncDoc(sections = sections)
    }

    private fun trackRecord(old: SyncRecord?, now: JsonObject?, at: Long): SyncRecord {
        if (now == null) {
            return when {
                old == null -> SyncRecord(deletedAt = at)
                old.deleted -> old
                else -> old.copy(deletedAt = at)
            }
        }
        val live = old?.takeUnless { it.deleted }
        val keys = now.keys + live?.fields?.keys.orEmpty()
        val fields = keys.associateWith { k ->
            val v = now[k] ?: JsonNull
            live?.fields?.get(k)?.takeIf { it.v == v } ?: SyncField(v, at)
        }
        return SyncRecord(fields, old?.deletedAt)
    }

    /**
     * دمج لكل حقل: الأحدث يفوز. القيمة الخاسرة تُحفظ في سجل التعارضات فقط إن كانت تعديلًا جديدًا
     * (تختلف عن آخر نسخة مشتركة base)، أي أن الحقل نفسه عُدّل على الجهازين.
     */
    fun merge(local: SyncDoc, remote: SyncDoc, base: SyncDoc = SyncDoc()): Merged {
        val conflicts = mutableListOf<SyncConflict>()
        val names = local.sections.keys + remote.sections.keys
        val sections = names.associateWith { name ->
            val a = local.sections[name].orEmpty()
            val b = remote.sections[name].orEmpty()
            (a.keys + b.keys).associateWith { id ->
                val x = a[id]
                val y = b[id]
                if (x == null || y == null) x ?: y!! else mergeRecord(Key(name, id), x, y, base.sections[name]?.get(id), conflicts)
            }
        }
        return Merged(SyncDoc(sections = sections), conflicts)
    }

    private data class Key(val section: String, val id: String)

    private fun mergeRecord(key: Key, x: SyncRecord, y: SyncRecord, base: SyncRecord?, out: MutableList<SyncConflict>): SyncRecord {
        val fields = (x.fields.keys + y.fields.keys).associateWith { k ->
            val f = x.fields[k]
            val g = y.fields[k]
            if (f == null || g == null) {
                f ?: g!!
            } else {
                val win = if (f.at != g.at) (if (f.at > g.at) f else g) else (if (f.v.toString() >= g.v.toString()) f else g)
                val lose = if (win === f) g else f
                if (lose.v != win.v && lose != base?.fields?.get(k)) out += SyncConflict(key.section, key.id, k, lose.v, lose.at, win.at)
                win
            }
        }
        val deletedAt = listOfNotNull(x.deletedAt, y.deletedAt).maxOrNull()
        return SyncRecord(fields, deletedAt)
    }

    /** حذف علامات الحذف الأقدم من 30 يومًا. */
    fun purge(doc: SyncDoc, now: Long): SyncDoc = doc.copy(
        sections = doc.sections.mapValues { (_, recs) ->
            recs.filterValues { !(it.deleted && it.deletedAt!! < now - TOMBSTONE_TTL_MS) }
        },
    )

    /** السجلات الحية فقط، بالشكل الذي تفهمه الأقسام. */
    fun live(doc: SyncDoc): Map<String, Map<String, JsonObject>> = doc.sections.mapValues { (_, recs) ->
        recs.filterValues { !it.deleted }.mapValues { (_, r) -> JsonObject(r.fields.mapValues { it.value.v }) }
    }
}

/** ترميز ملف المزامنة: JSON مضغوط برقم صيغة. الأحدث يقرأ الأقدم، والأقدم يطلب التحديث بدل إفساد البيانات. */
object SyncCodec {
    const val FORMAT = 1

    /** حد حجم الملف بعد فك الضغط (حماية من ملف ضخم أو تالف). */
    const val MAX_BYTES = 8 * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    sealed interface Decoded {
        data class Ok(val doc: SyncDoc) : Decoded
        data object NeedsUpdate : Decoded
        data object Invalid : Decoded
    }

    fun encode(doc: SyncDoc): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json.encodeToString(SyncDoc.serializer(), doc.copy(format = FORMAT)).toByteArray()) }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): Decoded {
        val text = runCatching {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { String(it.readNBytes(MAX_BYTES + 1)) }
        }.getOrNull() ?: return Decoded.Invalid
        if (text.length > MAX_BYTES) return Decoded.Invalid
        val format = runCatching { json.parseToJsonElement(text).jsonObject["format"]!!.jsonPrimitive.int }.getOrNull() ?: return Decoded.Invalid
        if (format > FORMAT) return Decoded.NeedsUpdate
        return runCatching { Decoded.Ok(json.decodeFromString(SyncDoc.serializer(), text)) }.getOrDefault(Decoded.Invalid)
    }
}
