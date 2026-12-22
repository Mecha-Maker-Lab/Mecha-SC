// قيم وحدود واضحة في سياقها
@file:Suppress("MagicNumber")

package com.mmlab.supercontroller.core.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mmlab.supercontroller.core.data.AppScope
import com.mmlab.supercontroller.core.domain.control.ControlMethod
import com.mmlab.supercontroller.core.domain.repo.ControlGoal
import com.mmlab.supercontroller.core.domain.repo.DarkStyle
import com.mmlab.supercontroller.core.domain.repo.QuickMode
import com.mmlab.supercontroller.core.domain.repo.Settings
import com.mmlab.supercontroller.core.domain.repo.SettingsChange
import com.mmlab.supercontroller.core.domain.repo.SettingsRepository
import com.mmlab.supercontroller.core.domain.repo.ThemeMode
import com.mmlab.supercontroller.core.domain.repo.WakeWordMode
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
        val carAddress = stringPreferencesKey("car_address")
        val carName = stringPreferencesKey("car_name")
        val reversed = booleanPreferencesKey("reversed")
        val safety = booleanPreferencesKey("safety_accepted")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val welcome = booleanPreferencesKey("welcome_shown")
        val theme = stringPreferencesKey("theme_mode")
        val darkStyle = stringPreferencesKey("dark_style")
        val sessions = intPreferencesKey("session_count")
        val methods = stringSetPreferencesKey("enabled_methods")
        val haptics = booleanPreferencesKey("haptics")
        val sound = booleanPreferencesKey("command_sound")
        val contrast = booleanPreferencesKey("high_contrast")
        val diagnostics = booleanPreferencesKey("diagnostics")
        val goal = stringPreferencesKey("goal")
        val mode = stringPreferencesKey("quick_mode")
        val preferredApp = stringPreferencesKey("preferred_app")
        val tips = stringSetPreferencesKey("seen_tips")
        val shizuku = booleanPreferencesKey("shizuku")
        val scrollAfterEnd = booleanPreferencesKey("auto_scroll_after_end")
        val scrollSeconds = intPreferencesKey("auto_scroll_seconds")
        val bubble = booleanPreferencesKey("mika_bubble")
        val wakeWord = stringPreferencesKey("wake_word")
        val bubbleSize = intPreferencesKey("mika_bubble_size")
        val uiSounds = booleanPreferencesKey("ui_sounds")
        val pro = booleanPreferencesKey("pro_mode")
        val cardOrder = stringPreferencesKey("card_order")
        val pinned = stringSetPreferencesKey("pinned_cards")
        val userName = stringPreferencesKey("user_name")
        val mikaVoice = stringPreferencesKey("mika_voice")
        val recent = stringPreferencesKey("recent_searches")
    }

    private val cached: StateFlow<Settings?> = context.settingsStore.data.map { p ->
        Settings(
            enabled = p[Keys.enabled] ?: true,
            carDeviceAddress = p[Keys.carAddress],
            carDeviceName = p[Keys.carName],
            reversed = p[Keys.reversed] ?: false,
            safetyAccepted = p[Keys.safety] ?: false,
            onboardingDone = p[Keys.onboarding] ?: false,
            welcomeShown = p[Keys.welcome] ?: false,
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            darkStyle = p[Keys.darkStyle]?.let { runCatching { DarkStyle.valueOf(it) }.getOrNull() } ?: DarkStyle.NAVY_NIGHT,
            highContrast = p[Keys.contrast] ?: false,
            sessionCount = p[Keys.sessions] ?: 0,
            // قيم محفوظة غير معروفة (من إصدار أحدث مثلًا) تُتجاهل بدل أن تُعطل التطبيق
            enabledMethods = p[Keys.methods]?.mapNotNull { runCatching { ControlMethod.valueOf(it) }.getOrNull() }?.toSet()
                ?: setOf(ControlMethod.BLUETOOTH_MEDIA),
            haptics = p[Keys.haptics] ?: true,
            commandSound = p[Keys.sound] ?: true,
            diagnostics = p[Keys.diagnostics] ?: true,
            goal = p[Keys.goal]?.let { runCatching { ControlGoal.valueOf(it) }.getOrNull() },
            quickMode = p[Keys.mode]?.let { runCatching { QuickMode.valueOf(it) }.getOrNull() },
            preferredApp = p[Keys.preferredApp],
            seenTips = p[Keys.tips].orEmpty(),
            shizuku = p[Keys.shizuku] ?: false,
            autoScrollAfterEnd = p[Keys.scrollAfterEnd] ?: true,
            autoScrollSeconds = (p[Keys.scrollSeconds] ?: 15).coerceIn(3, 300),
            mikaBubble = p[Keys.bubble] ?: false,
            wakeWord = p[Keys.wakeWord]?.let { runCatching { WakeWordMode.valueOf(it) }.getOrNull() } ?: WakeWordMode.OFF,
            bubbleSize = (p[Keys.bubbleSize] ?: Settings.BUBBLE_DEFAULT).coerceIn(Settings.BUBBLE_MIN, Settings.BUBBLE_MAX),
            uiSounds = p[Keys.uiSounds] ?: false,
            proMode = p[Keys.pro] ?: false,
            cardOrder = p[Keys.cardOrder].lines(),
            pinnedCards = p[Keys.pinned].orEmpty(),
            userName = p[Keys.userName].orEmpty(),
            mikaVoice = p[Keys.mikaVoice],
            recentSearches = p[Keys.recent].lines(),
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
    override suspend fun setWelcomeShown() = edit { it[Keys.welcome] = true }
    override suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.theme] = mode.name }
    override suspend fun setDarkStyle(style: DarkStyle) = edit { it[Keys.darkStyle] = style.name }
    override suspend fun incrementSession() = edit { it[Keys.sessions] = (it[Keys.sessions] ?: 0) + 1 }
    override suspend fun setMethodEnabled(method: ControlMethod, enabled: Boolean) = edit {
        val current = it[Keys.methods] ?: setOf(ControlMethod.BLUETOOTH_MEDIA.name)
        it[Keys.methods] = if (enabled) current + method.name else current - method.name
    }
    override suspend fun setHaptics(enabled: Boolean) = edit { it[Keys.haptics] = enabled }
    override suspend fun setCommandSound(enabled: Boolean) = edit { it[Keys.sound] = enabled }

    override suspend fun apply(change: SettingsChange) = edit { p ->
        when (change) {
            is SettingsChange.HighContrast -> p[Keys.contrast] = change.on

            is SettingsChange.Diagnostics -> p[Keys.diagnostics] = change.on

            is SettingsChange.Goal -> p[Keys.goal] = change.goal.name

            is SettingsChange.Mode -> change.mode.let { m -> if (m == null) p.remove(Keys.mode) else p[Keys.mode] = m.name }

            is SettingsChange.PreferredApp -> change.pkg.let { v -> if (v == null) p.remove(Keys.preferredApp) else p[Keys.preferredApp] = v }

            is SettingsChange.TipSeen -> p[Keys.tips] = p[Keys.tips].orEmpty() + change.tip

            is SettingsChange.Shizuku -> p[Keys.shizuku] = change.on

            is SettingsChange.AutoScroll -> {
                p[Keys.scrollAfterEnd] = change.afterEnd
                p[Keys.scrollSeconds] = change.seconds.coerceIn(3, 300)
            }

            is SettingsChange.MikaBubble -> p[Keys.bubble] = change.on

            is SettingsChange.WakeWord -> p[Keys.wakeWord] = change.mode.name

            is SettingsChange.BubbleSize -> p[Keys.bubbleSize] = change.dp.coerceIn(Settings.BUBBLE_MIN, Settings.BUBBLE_MAX)

            is SettingsChange.UiSounds -> p[Keys.uiSounds] = change.on

            is SettingsChange.ProMode -> p[Keys.pro] = change.on

            is SettingsChange.CardOrder -> p[Keys.cardOrder] = change.keys.joinToString("\n")

            is SettingsChange.PinCard -> p[Keys.pinned] = p[Keys.pinned].orEmpty().let { if (change.pinned) it + change.key else it - change.key }

            is SettingsChange.UserName -> p[Keys.userName] = change.name.trim().take(NAME_MAX)

            is SettingsChange.MikaVoice -> change.voice.let { v -> if (v == null) p.remove(Keys.mikaVoice) else p[Keys.mikaVoice] = v }

            is SettingsChange.RecentSearch -> {
                val q = change.query?.replace('\n', ' ')?.trim()
                if (q ==
                    null
                ) {
                    p.remove(Keys.recent)
                } else {
                    p[Keys.recent] =
                        (listOf(q) + p[Keys.recent].lines().filter { it != q }).filter(String::isNotEmpty).take(Settings.RECENT_MAX).joinToString("\n")
                }
            }
        }
    }

    // نبقي عدّاد الجلسات كي لا تظهر الإعلانات في جلسة "أولى" جديدة بعد المسح
    override suspend fun clear() = edit { prefs ->
        val sessions = prefs[Keys.sessions]
        prefs.clear()
        if (sessions != null) prefs[Keys.sessions] = sessions
    }

    /** قائمة نصوص محفوظة سطرًا سطرًا. */
    private fun String?.lines(): List<String> = this?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    private companion object {
        const val NAME_MAX = 40
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }
}
