package com.mmlab.supercontroller.core.sync

import android.content.Context
import android.util.AtomicFile
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.supercontroller.core.domain.di.IoDispatcher
import com.mmlab.supercontroller.core.domain.sync.SyncConflict
import com.mmlab.supercontroller.core.domain.sync.SyncDoc
import com.mmlab.supercontroller.core.domain.sync.SyncError
import com.mmlab.supercontroller.core.domain.sync.SyncStateStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.syncPrefs by preferencesDataStore("sync")

/** إعداد المزامنة المحفوظ: مفعّلة أم لا، والحساب (يُعرض في الإعدادات فقط)، وآخر نتيجة. */
data class SyncPrefs(val enabled: Boolean = false, val account: String? = null, val lastSyncAt: Long? = null, val error: SyncError? = null)

/**
 * حالة المزامنة على الهاتف. كل شيء في مساحة لا تُنسخ احتياطيًا (noBackupFilesDir وقواعد النسخ الاحتياطي
 * التي تضم ملفات محددة فقط)، والكتابة ذرّية: الملف كاملًا أو لا شيء.
 */
@Singleton
class SyncStore @Inject constructor(@ApplicationContext private val context: Context, @IoDispatcher private val io: CoroutineDispatcher) : SyncStateStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val dir get() = File(context.noBackupFilesDir, "sync").apply { mkdirs() }
    private val enabledKey = booleanPreferencesKey("enabled")
    private val accountKey = stringPreferencesKey("account")
    private val lastKey = longPreferencesKey("last")
    private val errorKey = stringPreferencesKey("error")

    val prefs: Flow<SyncPrefs> = context.syncPrefs.data.map { p ->
        SyncPrefs(p[enabledKey] ?: false, p[accountKey], p[lastKey], p[errorKey]?.let { e -> SyncError.entries.firstOrNull { it.name == e } })
    }

    suspend fun current(): SyncPrefs = prefs.first()

    suspend fun connect(account: String?) {
        context.syncPrefs.edit {
            it[enabledKey] = true
            if (account != null) it[accountKey] = account
            it.remove(errorKey)
        }
    }

    suspend fun setEnabled(on: Boolean) {
        context.syncPrefs.edit { it[enabledKey] = on }
    }

    /** نسيان الحساب وحالة المزامنة (البيانات المحلية نفسها لا تُمس). */
    suspend fun forget() {
        context.syncPrefs.edit { it.clear() }
        withContext(io) { dir.deleteRecursively() }
    }

    override suspend fun recordResult(atUtcMs: Long, error: SyncError?) {
        context.syncPrefs.edit {
            if (error == null) {
                it[lastKey] = atUtcMs
                it.remove(errorKey)
            } else {
                it[errorKey] = error.name
            }
        }
    }

    override suspend fun shadow(): SyncDoc? = read(SHADOW)?.let { runCatching { json.decodeFromString(SyncDoc.serializer(), it) }.getOrNull() }

    override suspend fun saveShadow(doc: SyncDoc?) {
        if (doc == null) withContext(io) { AtomicFile(File(dir, SHADOW)).delete() } else write(SHADOW, json.encodeToString(SyncDoc.serializer(), doc))
    }

    /** سجل التعارضات: آخر 200 قيمة خاسرة تبقى على الهاتف. */
    override suspend fun addConflicts(list: List<SyncConflict>) {
        val ser = ListSerializer(SyncConflict.serializer())
        val old = read(CONFLICTS)?.let { runCatching { json.decodeFromString(ser, it) }.getOrNull() }.orEmpty()
        write(CONFLICTS, json.encodeToString(ser, (old + list).takeLast(MAX_CONFLICTS)))
    }

    private suspend fun read(name: String): String? = withContext(io) {
        val f = AtomicFile(File(dir, name))
        if (!f.baseFile.exists()) null else runCatching { f.readFully().decodeToString() }.getOrNull()
    }

    private suspend fun write(name: String, text: String) = withContext(io) {
        val f = AtomicFile(File(dir, name))
        val out = f.startWrite()
        try {
            out.write(text.toByteArray())
            f.finishWrite(out)
        } catch (e: java.io.IOException) {
            f.failWrite(out)
            throw e
        }
    }

    private companion object {
        const val SHADOW = "shadow.json"
        const val CONFLICTS = "conflicts.json"
        const val MAX_CONFLICTS = 200
    }
}
