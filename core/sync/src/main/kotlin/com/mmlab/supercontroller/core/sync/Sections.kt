package com.mmlab.supercontroller.core.sync

import com.mmlab.supercontroller.core.domain.automation.Action
import com.mmlab.supercontroller.core.domain.automation.Automation
import com.mmlab.supercontroller.core.domain.automation.AutomationCodec
import com.mmlab.supercontroller.core.domain.automation.AutomationLimits
import com.mmlab.supercontroller.core.domain.automation.AutomationRepository
import com.mmlab.supercontroller.core.domain.control.BindingRepository
import com.mmlab.supercontroller.core.domain.control.Bindings
import com.mmlab.supercontroller.core.domain.control.DefaultBindings
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.core.domain.sync.SyncSection
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** الأتمتة بلا أسرار: ترويسات Webhook تبقى مشفّرة على كل هاتف ولا تُزامَن. */
class AutomationsSection @Inject constructor(private val repo: AutomationRepository) : SyncSection {
    override val name = "automations"
    override val changes: Flow<Any?> = repo.automations

    override suspend fun read(): Map<String, JsonObject> = repo.all().associate { a ->
        val obj = AutomationCodec.json.encodeToJsonElement(Automation.serializer(), AutomationCodec.stripSecrets(a)).jsonObject
        a.id to JsonObject(obj - LOCAL_FIELDS)
    }

    override suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>) {
        (before.keys - after.keys).forEach { repo.delete(it) }
        after.filter { (id, obj) -> before[id] != obj }.forEach { (id, obj) ->
            val incoming = runCatching {
                AutomationCodec.json.decodeFromJsonElement(Automation.serializer(), JsonObject(obj + ("id" to JsonPrimitive(id))))
            }.getOrNull() ?: return@forEach
            if (AutomationLimits.validate(incoming).isNotEmpty()) return@forEach
            repo.save(keepLocalSecrets(incoming, repo.get(id)))
        }
    }

    // ترويسات Webhook المحلية تنتقل للخطوة نفسها إن بقي عنوانها كما هو
    private fun keepLocalSecrets(incoming: Automation, local: Automation?): Automation {
        if (local == null) return incoming
        return incoming.copy(
            actions = incoming.actions.mapIndexed { i, step ->
                val act = step.action
                val old = local.actions.getOrNull(i)?.action
                if (act is Action.Webhook && old is Action.Webhook && old.url == act.url) step.copy(action = act.copy(headers = old.headers)) else step
            },
        )
    }

    private companion object {
        val LOCAL_FIELDS = setOf("id", "createdAt", "updatedAt")
    }
}

/** تعديلات ربط الأزرار (الملفات الشخصية للتحكم). */
class BindingsSection @Inject constructor(private val repo: BindingRepository) : SyncSection {
    override val name = "bindings"
    override val changes: Flow<Any?> = repo.overrides

    override suspend fun read(): Map<String, JsonObject> = repo.overrides.first().entries.associate { (k, v) ->
        Bindings.encodeKey(k) to buildJsonObject { put("a", Bindings.encode(v)) }
    }

    override suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>) {
        // المحذوف يعود للافتراضي
        (before.keys - after.keys).forEach { k -> Bindings.decodeKey(k)?.let { repo.set(it, DefaultBindings.all[it]) } }
        after.filter { (k, v) -> before[k] != v }.forEach { (k, v) ->
            val key = Bindings.decodeKey(k) ?: return@forEach
            val (ok, a) = Bindings.decode((v["a"] as? JsonPrimitive)?.contentOrNull ?: return@forEach)
            if (ok) repo.set(key, a)
        }
    }
}

/** الإعدادات العامة التي تخص المستخدم لا الهاتف (المظهر والاهتزاز والتمرير...). */
class SettingsSection @Inject constructor(private val repo: SettingsRepository) : SyncSection {
    override val name = "settings"
    override val changes: Flow<Any?> = repo.settings

    override suspend fun read(): Map<String, JsonObject> {
        val s = repo.current()
        return mapOf(
            ID to buildJsonObject {
                put("themeMode", s.themeMode.name)
                put("darkStyle", s.darkStyle.name)
                put("highContrast", s.highContrast)
                put("haptics", s.haptics)
                put("commandSound", s.commandSound)
                put("reversed", s.reversed)
                put("autoScrollAfterEnd", s.autoScrollAfterEnd)
                put("autoScrollSeconds", s.autoScrollSeconds)
            },
        )
    }

    // مفاتيح منطقية: القراءة من الإعدادات والدالة التي تكتبها
    private val switches: List<Triple<String, (Settings) -> Boolean, suspend (Boolean) -> Unit>> = listOf(
        Triple("highContrast", Settings::highContrast) { v -> repo.apply(SettingsChange.HighContrast(v)) },
        Triple("haptics", Settings::haptics) { v -> repo.setHaptics(v) },
        Triple("commandSound", Settings::commandSound) { v -> repo.setCommandSound(v) },
        Triple("reversed", Settings::reversed) { v -> repo.setReversed(v) },
    )

    override suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>) {
        val o = after[ID] ?: return
        val s = repo.current()
        o.str("themeMode")?.let { v -> ThemeMode.entries.firstOrNull { it.name == v } }?.takeIf { it != s.themeMode }?.let { repo.setThemeMode(it) }
        o.str("darkStyle")?.let { v -> DarkStyle.entries.firstOrNull { it.name == v } }?.takeIf { it != s.darkStyle }?.let { repo.setDarkStyle(it) }
        switches.forEach { (key, get, set) -> o.bool(key)?.takeIf { it != get(s) }?.let { set(it) } }
        val afterEnd = o.bool("autoScrollAfterEnd") ?: s.autoScrollAfterEnd
        val seconds = o.int("autoScrollSeconds") ?: s.autoScrollSeconds
        if (afterEnd != s.autoScrollAfterEnd || seconds != s.autoScrollSeconds) repo.apply(SettingsChange.AutoScroll(afterEnd, seconds))
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull

    private companion object {
        const val ID = "app"
    }
}
