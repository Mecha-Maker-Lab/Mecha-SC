package com.mmlab.supercontroller.core.devices

import com.mmlab.supercontroller.core.domain.sync.SyncSection
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * قائمة الاتصالات والأجهزة للمزامنة (بلا أسرار: الرموز ومفاتيح الاقتران تبقى مشفّرة على كل هاتف،
 * فيطلب الهاتف الجديد إعادة الاقتران). المعرّفات: "l:" للاتصال و"d:" للجهاز.
 */
class DevicesSyncSection @Inject constructor(private val store: DevicesStore) : SyncSection {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    override val name = "devices"
    override val changes: Flow<Any?> = store.data

    override suspend fun read(): Map<String, JsonObject> {
        val d = store.current()
        return d.links.associate { LINK + it.id to json.encodeToJsonElement(Link.serializer(), it).jsonObject } +
            d.devices.associate { DEVICE + it.id to json.encodeToJsonElement(Paired.serializer(), it).jsonObject }
    }

    override suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>) {
        val removed = before.keys - after.keys
        val changed = after.filter { (k, v) -> before[k] != v }
        if (removed.isEmpty() && changed.isEmpty()) return
        store.update { d ->
            val links = d.links.associateBy { LINK + it.id }.toMutableMap()
            val devices = d.devices.associateBy { DEVICE + it.id }.toMutableMap()
            removed.forEach {
                links.remove(it)
                devices.remove(it)
            }
            changed.forEach { (k, v) ->
                when {
                    k.startsWith(LINK) -> decode(Link.serializer(), v)?.let { links[k] = it }
                    k.startsWith(DEVICE) -> decode(Paired.serializer(), v)?.let { devices[k] = it }
                }
            }
            d.copy(links = links.values.toList(), devices = devices.values.toList())
        }
    }

    private fun <T> decode(s: kotlinx.serialization.KSerializer<T>, v: JsonObject): T? = runCatching { json.decodeFromJsonElement(s, v) }.getOrNull()

    private companion object {
        const val LINK = "l:"
        const val DEVICE = "d:"
    }
}
