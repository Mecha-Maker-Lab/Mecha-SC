package com.mmlab.oztok.core.data.balance

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.oztok.core.domain.balance.LedgerState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/** حفظ النسخة المحلية من الرصيد والطابور، كي يستمر العمل دون إنترنت وبعد إعادة التشغيل. */
interface LedgerStore {
    suspend fun load(): LedgerState
    suspend fun save(state: LedgerState)
}

private val Context.ledgerStore by preferencesDataStore("ledger")

@Singleton
class DataStoreLedgerStore @Inject constructor(@ApplicationContext private val context: Context) : LedgerStore {
    private val key = stringPreferencesKey("state")
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): LedgerState = context.ledgerStore.data.first()[key]
        ?.let { runCatching { json.decodeFromString(LedgerState.serializer(), it) }.getOrNull() } ?: LedgerState()

    override suspend fun save(state: LedgerState) {
        context.ledgerStore.edit { it[key] = json.encodeToString(LedgerState.serializer(), state) }
    }
}
