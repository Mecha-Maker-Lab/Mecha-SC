package com.mmlab.supercontroller.core.domain.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** قيمة حقل واحد مع وقت آخر تعديل له (UTC بالملّي ثانية). */
@Serializable
data class SyncField(val v: JsonElement, val at: Long)

/** سجل واحد (أتمتة، ربط زر، جهاز...). deletedAt: علامة حذف ناعم تُنقل للأجهزة الأخرى. */
@Serializable
data class SyncRecord(val fields: Map<String, SyncField> = emptyMap(), val deletedAt: Long? = null) {
    /** آخر تعديل لأي حقل. */
    val editedAt: Long get() = fields.values.maxOfOrNull { it.at } ?: 0

    /** محذوف إن كان الحذف بعد آخر تعديل؛ تعديل أحدث من الحذف يعيده (لا نضيّع إدخال المستخدم). */
    val deleted: Boolean get() = deletedAt != null && deletedAt >= editedAt
}

/** ملف المزامنة كاملًا: رقم صيغة، ثم أقسام، وكل قسم سجلات بمعرّفاتها. */
@Serializable
data class SyncDoc(val format: Int = SyncCodec.FORMAT, val sections: Map<String, Map<String, SyncRecord>> = emptyMap())

/** قيمة خسرت التعارض (الحقل نفسه عُدّل على جهازين): تبقى في سجل محلي فلا يضيع إدخال المستخدم. */
@Serializable
data class SyncConflict(val section: String, val id: String, val field: String, val lost: JsonElement, val lostAt: Long, val keptAt: Long)

/** أسباب توقف المزامنة، ولكل سبب رسالة وإجراء إصلاح في الإعدادات. */
enum class SyncError { OFFLINE, REVOKED, STORAGE_FULL, NEEDS_UPDATE, FAILED }

/** حالة المزامنة كما تظهر في الإعدادات وحدها. */
data class SyncStatus(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val account: String? = null,
    val lastSyncAt: Long? = null,
    val error: SyncError? = null,
    val running: Boolean = false,
)

/**
 * قسم يُزامَن (تسجّله كل وحدة عبر Hilt @IntoSet). السجلات كائنات JSON بلا أي أسرار؛
 * كل مفتاح أعلى مستوى في الكائن حقل يُدمج وحده.
 */
interface SyncSection {
    val name: String

    /** يصدر عند أي تغيير محلي (لجدولة إرسال مؤجَّل). */
    val changes: Flow<Any?>

    suspend fun read(): Map<String, JsonObject>

    /** يطبّق الفرق فقط بين ما قُرئ وما بعد الدمج، فلا يمسّ سجلًا لم يتغير. */
    suspend fun write(before: Map<String, JsonObject>, after: Map<String, JsonObject>)
}

/** نتيجة عملية على التخزين البعيد (Drive أو بديله في الاختبارات). */
sealed interface Remote<out T> {
    data class Ok<T>(val value: T) : Remote<T>
    data class Fail(val error: SyncError) : Remote<Nothing>
}

/** التخزين البعيد: مجلد بيانات التطبيق المخفي في Drive المستخدم. الكتابة ذرّية (ملف جديد كامل أو لا شيء). */
interface RemoteStore {
    /** أحدث نسخة، أو null إن لم توجد. */
    suspend fun read(): Remote<ByteArray?>

    /** كتابة نسخة جديدة مع الإبقاء على 3 نسخ سابقة. */
    suspend fun write(bytes: ByteArray): Remote<Unit>

    /** حذف كل نسخ التطبيق من Drive. */
    suspend fun clear(): Remote<Unit>
}

/** حالة المزامنة المحلية: آخر نسخة مدموجة، وسجل التعارضات، والحالة. */
interface SyncStateStore {
    suspend fun shadow(): SyncDoc?
    suspend fun saveShadow(doc: SyncDoc?)
    suspend fun addConflicts(list: List<SyncConflict>)
    suspend fun recordResult(atUtcMs: Long, error: SyncError?)
}

/** واجهة الإعدادات للمزامنة. */
interface SyncController {
    val status: Flow<SyncStatus>

    /** تشغيل/إيقاف المزامنة (الربط بالحساب يتم من شاشة النشاط). */
    suspend fun setEnabled(on: Boolean)

    /** مزامنة الآن (تُجدول مع شرط الشبكة). */
    fun requestSync()

    /** حذف نسخ Drive (من «امسح بياناتي من الهاتف وDrive»). */
    suspend fun clearRemote(): Boolean

    /** فصل الحساب: يوقف المزامنة وينسى الحساب، والبيانات المحلية تبقى. */
    suspend fun disconnect()
}

/**
 * ربط مستخدم Firebase المجهول بحساب Google (نسخة المتجر) كي يبقى رصيد الرموز بعد إعادة التثبيت.
 * نسخة المالك بلا خادم: available = false.
 */
interface AccountLinker {
    val available: Boolean

    /** true إن صار المستخدم مرتبطًا (ربط جديد أو استعادة حساب مرتبط سابقًا). */
    suspend fun link(idToken: String): Boolean
}

/** إعداد المزامنة من التطبيق: معرّف عميل الويب لـ Google (فارغ ⇒ لا ربط Firebase، وDrive وحده). */
data class SyncConfig(val webClientId: String)
