package com.redstar.ai.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.redstar.ai.domain.model.ModelCatalog
import com.redstar.ai.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "redstar_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("language")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val PRIVACY_REDACT = booleanPreferencesKey("privacy_redact")
        val PREFERRED_MODEL = stringPreferencesKey("preferred_model")
        val GUEST_COUNT = intPreferencesKey("guest_count")
        val GUEST_DATE = stringPreferencesKey("guest_date")
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val savedDate = prefs[Keys.GUEST_DATE] ?: ""
        val today = todayKey()
        val guestCount = if (savedDate == today) prefs[Keys.GUEST_COUNT] ?: 0 else 0
        UserSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            language = prefs[Keys.LANGUAGE] ?: "Indonesia",
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: false,
            voiceLanguage = prefs[Keys.VOICE_LANGUAGE] ?: "id-ID",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            floatingEnabled = prefs[Keys.FLOATING_ENABLED] ?: false,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            privacyRedactHistory = prefs[Keys.PRIVACY_REDACT] ?: false,
            preferredModelId = prefs[Keys.PREFERRED_MODEL] ?: ModelCatalog.DEFAULT_MODEL_ID,
            guestMessagesToday = guestCount,
            guestDateKey = today
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) = context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    suspend fun setLanguage(lang: String) = context.dataStore.edit { it[Keys.LANGUAGE] = lang }
    suspend fun setFontScale(scale: Float) = context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    suspend fun setVoiceAutoSpeak(enabled: Boolean) = context.dataStore.edit { it[Keys.VOICE_AUTO_SPEAK] = enabled }
    suspend fun setVoiceLanguage(langTag: String) = context.dataStore.edit { it[Keys.VOICE_LANGUAGE] = langTag }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setFloatingEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.FLOATING_ENABLED] = enabled }
    suspend fun setMemoryEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    suspend fun setPrivacyRedact(enabled: Boolean) = context.dataStore.edit { it[Keys.PRIVACY_REDACT] = enabled }
    suspend fun setPreferredModel(modelId: String) = context.dataStore.edit { it[Keys.PREFERRED_MODEL] = modelId }

    suspend fun consumeGuestMessage(): Boolean {
        var allowed = false
        val today = todayKey()
        context.dataStore.edit { prefs ->
            val currentCount = if (prefs[Keys.GUEST_DATE] == today) prefs[Keys.GUEST_COUNT] ?: 0 else 0
            if (currentCount < UserSettings.DAILY_GUEST_LIMIT) {
                prefs[Keys.GUEST_DATE] = today
                prefs[Keys.GUEST_COUNT] = currentCount + 1
                allowed = true
            }
        }
        return allowed
    }
}
