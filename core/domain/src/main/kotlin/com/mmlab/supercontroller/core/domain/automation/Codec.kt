package com.mmlab.supercontroller.core.domain.automation

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * ملف التصدير/المشاركة (ملف وQR). يحمل رقم صيغة: الأحدث يقرأ الأقدم، والأقدم يطلب التحديث بدل إفساد البيانات.
 * لا يحمل أبدًا بيانات اعتماد: ترويسات Webhook ورموز الأجهزة تُزال قبل الكتابة.
 */
@Serializable
data class ShareFile(val format: Int = AutomationCodec.FORMAT, val automations: List<Automation>)

object AutomationCodec {
    /** رقم صيغة الملف الحالية. */
    const val FORMAT = 1

    /** حد حجم الملف المستورد (حماية من ملفات ضخمة). */
    const val MAX_IMPORT_BYTES = 512 * 1024

    val json = Json {
        classDiscriminator = "kind"
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(a: Automation): String = json.encodeToString(Automation.serializer(), a)

    fun decode(s: String): Automation? = runCatching { json.decodeFromString(Automation.serializer(), s) }.getOrNull()

    /** نتيجة الاستيراد. */
    sealed interface ImportResult {
        data class Ok(val automations: List<Automation>) : ImportResult
        data object NeedsUpdate : ImportResult
        data object Invalid : ImportResult
    }

    /** ملف للمشاركة: بلا بيانات اعتماد. */
    fun export(list: List<Automation>): String = json.encodeToString(ShareFile.serializer(), ShareFile(automations = list.map(::stripSecrets)))

    fun import(text: String): ImportResult {
        if (text.length > MAX_IMPORT_BYTES) return ImportResult.Invalid
        val format = runCatching { json.parseToJsonElement(text) }.getOrNull()
            ?.let { (it as? kotlinx.serialization.json.JsonObject)?.get("format") }
            ?.let { runCatching { it.toString().toInt() }.getOrNull() } ?: return ImportResult.Invalid
        if (format > FORMAT) return ImportResult.NeedsUpdate
        val file = runCatching { json.decodeFromString(ShareFile.serializer(), text) }.getOrNull() ?: return ImportResult.Invalid
        val valid = file.automations.map(::stripSecrets).filter { AutomationLimits.validate(it).isEmpty() }
        return if (valid.isEmpty() && file.automations.isNotEmpty()) ImportResult.Invalid else ImportResult.Ok(valid)
    }

    /** إزالة الأسرار: ترويسات Webhook تُحذف كلها (قد تحمل Authorization). */
    fun stripSecrets(a: Automation): Automation = a.copy(
        actions = a.actions.map { step ->
            val act = step.action
            if (act is Action.Webhook) step.copy(action = act.copy(headers = emptyMap())) else step
        },
    )
}
