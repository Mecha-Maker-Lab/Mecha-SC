package com.mmlab.supercontroller.core.devices

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.devicesStore by preferencesDataStore("devices")

/** تخزين الاتصالات والأجهزة المقترنة على الهاتف (JSON واحد، بلا أسرار). */
@Singleton
class DevicesStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("data")

    val data: Flow<DevicesData> = context.devicesStore.data.map { decode(it[key]) }

    suspend fun current(): DevicesData = data.first()

    suspend fun update(change: (DevicesData) -> DevicesData) {
        context.devicesStore.edit { it[key] = json.encodeToString(DevicesData.serializer(), change(decode(it[key]))) }
    }

    private fun decode(raw: String?): DevicesData =
        raw?.let { runCatching { json.decodeFromString(DevicesData.serializer(), it) }.getOrNull() } ?: DevicesData()
}
