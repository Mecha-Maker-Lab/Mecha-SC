package com.mmlab.mechasm.core.data.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.mechasm.core.data.AppScope
import com.mmlab.mechasm.core.domain.control.ControlMethod
import com.mmlab.mechasm.core.domain.repo.DarkStyle
import com.mmlab.mechasm.core.domain.repo.Settings
import com.mmlab.mechasm.core.domain.repo.SettingsChange
import com.mmlab.mechasm.core.domain.repo.SettingsRepository
import com.mmlab.mechasm.core.domain.repo.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.settingsStore by preferencesDataStore("settings")

/**
 * الإعدادات في DataStore، مع نسخة في الذاكرة كي تُقرأ عند كل ضغطة زر دون انتظار القرص
 * (جزء من هدف الاستجابة خلال 150ms).
 */
@Singleton
class DataStoreSettingsRepository @Inject constructor(@ApplicationContext private val context: Context, @AppScope scope: CoroutineScope) : SettingsRepository {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val theme = stringPreferencesKey("theme_mode")
        val darkStyle = stringPreferencesKey("dark_style")
        val sessions = intPreferencesKey("session_count")
        val methods = stringSetPreferencesKey("enabled_methods")
        val haptics = booleanPreferencesKey("haptics")
        val diagnostics = booleanPreferencesKey("diagnostics")
        val contrast = booleanPreferencesKey("high_contrast")
        val scrollSeconds = intPreferencesKey("auto_scroll_seconds")
        val uiSounds = booleanPreferencesKey("ui_sounds")
    }

    private val defaults = Settings()

    private val cached: StateFlow<Settings?> = context.settingsStore.data.map { p ->
        Settings(
            enabled = p[Keys.enabled] ?: defaults.enabled,
            onboardingDone = p[Keys.onboarding] ?: defaults.onboardingDone,
            // قيم محفوظة غير معروفة (من إصدار أحدث مثلًا) تُتجاهل بدل أن تُعطل التطبيق
            themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.theme] } ?: defaults.themeMode,
            darkStyle = DarkStyle.entries.firstOrNull { it.name == p[Keys.darkStyle] } ?: defaults.darkStyle,
            highContrast = p[Keys.contrast] ?: defaults.highContrast,
            sessionCount = p[Keys.sessions] ?: 0,
            enabledMethods = p[Keys.methods]?.let { saved -> ControlMethod.entries.filter { it.name in saved }.toSet() } ?: defaults.enabledMethods,
            haptics = p[Keys.haptics] ?: defaults.haptics,
            diagnostics = p[Keys.diagnostics] ?: defaults.diagnostics,
            uiSounds = p[Keys.uiSounds] ?: defaults.uiSounds,
            autoScrollSeconds = seconds(p[Keys.scrollSeconds] ?: defaults.autoScrollSeconds),
        )
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: Flow<Settings> = cached.filterNotNull()

    override suspend fun current(): Settings = cached.value ?: settings.first()

    override suspend fun apply(change: SettingsChange) {
        context.settingsStore.edit { write(it, change) }
    }

    private fun write(p: MutablePreferences, change: SettingsChange) = when (change) {
        is SettingsChange.Enabled -> p[Keys.enabled] = change.on

        SettingsChange.OnboardingDone -> p[Keys.onboarding] = true

        is SettingsChange.Theme -> p[Keys.theme] = change.mode.name

        is SettingsChange.Dark -> p[Keys.darkStyle] = change.style.name

        is SettingsChange.HighContrast -> p[Keys.contrast] = change.on

        is SettingsChange.Haptics -> p[Keys.haptics] = change.on

        is SettingsChange.Diagnostics -> p[Keys.diagnostics] = change.on

        is SettingsChange.UiSounds -> p[Keys.uiSounds] = change.on

        is SettingsChange.AutoScroll -> p[Keys.scrollSeconds] = seconds(change.seconds)

        SettingsChange.NewSession -> p[Keys.sessions] = (p[Keys.sessions] ?: 0) + 1

        is SettingsChange.Method -> {
            val current = p[Keys.methods] ?: defaults.enabledMethods.map { it.name }.toSet()
            p[Keys.methods] = if (change.on) current + change.method.name else current - change.method.name
        }
    }

    override suspend fun clear() {
        context.settingsStore.edit { it.clear() }
    }

    private fun seconds(v: Int) = v.coerceIn(Settings.AUTO_SCROLL_MIN, Settings.AUTO_SCROLL_MAX)
}
