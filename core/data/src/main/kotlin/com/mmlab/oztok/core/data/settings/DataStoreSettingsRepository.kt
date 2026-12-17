package com.mmlab.oztok.core.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.oztok.core.data.AppScope
import com.mmlab.oztok.core.domain.repo.Settings
import com.mmlab.oztok.core.domain.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore by preferencesDataStore("settings")

/**
 * الإعدادات في DataStore، مع نسخة في الذاكرة كي تُقرأ عند كل ضغطة زر دون انتظار القرص
 * (جزء من هدف الاستجابة خلال 150ms).
 */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @AppScope scope: CoroutineScope,
) : SettingsRepository {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val carAddress = stringPreferencesKey("car_address")
        val carName = stringPreferencesKey("car_name")
        val reversed = booleanPreferencesKey("reversed")
        val safety = booleanPreferencesKey("safety_accepted")
        val onboarding = booleanPreferencesKey("onboarding_done")
    }

    private val cached: StateFlow<Settings?> = context.settingsStore.data.map { p ->
        Settings(
            enabled = p[Keys.enabled] ?: true,
            carDeviceAddress = p[Keys.carAddress],
            carDeviceName = p[Keys.carName],
            reversed = p[Keys.reversed] ?: false,
            safetyAccepted = p[Keys.safety] ?: false,
            onboardingDone = p[Keys.onboarding] ?: false,
        )
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: Flow<Settings> = cached.filterNotNull()

    override suspend fun current(): Settings = cached.value ?: settings.first()

    override suspend fun setEnabled(value: Boolean) = edit { it[Keys.enabled] = value }
    override suspend fun setCarDevice(address: String, name: String) = edit {
        it[Keys.carAddress] = address
        it[Keys.carName] = name
    }
    override suspend fun setReversed(value: Boolean) = edit { it[Keys.reversed] = value }
    override suspend fun setSafetyAccepted() = edit { it[Keys.safety] = true }
    override suspend fun setOnboardingDone() = edit { it[Keys.onboarding] = true }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }
}
