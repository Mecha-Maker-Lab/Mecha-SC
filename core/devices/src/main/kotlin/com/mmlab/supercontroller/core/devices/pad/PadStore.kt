package com.mmlab.supercontroller.core.devices.pad

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.padStore by preferencesDataStore("gamepad")

/** ملفات اليد محفوظة على الهاتف فقط. */
@Singleton
class PadStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("data")

    val data: Flow<PadData> = context.padStore.data.map { decode(it[key]) }

    suspend fun update(change: (PadData) -> PadData) {
        context.padStore.edit { it[key] = json.encodeToString(PadData.serializer(), change(decode(it[key]))) }
    }

    private fun decode(raw: String?): PadData =
        raw?.let { runCatching { json.decodeFromString(PadData.serializer(), it) }.getOrNull() }?.takeIf { it.profiles.isNotEmpty() } ?: PadData()
}
