package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.wakePactDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wakepact_settings",
)

data class AppPreferences(
    val defaultMessageTemplate: String = DEFAULT_ALERT_TEMPLATE,
    val allClearTemplate: String = DEFAULT_ALL_CLEAR_TEMPLATE,
    val defaultGraceMinutes: Int = 3,
    val defaultChallengeType: String = ChallengeType.HOLD,
    val sendAllClearOffer: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val use24HourFormat: Boolean = false,
    val smsApiBaseUrl: String = "",
) {
    companion object {
        const val DEFAULT_ALERT_TEMPLATE =
            "Hey {name}, I missed my {time} alarm ({label}). Please call or text to make sure I'm awake!"
        const val DEFAULT_ALL_CLEAR_TEMPLATE =
            "Hey {name}, false alarm — I'm awake now! Thanks for having my back."
    }
}

class SettingsPreferences(private val context: Context) {
    private object Keys {
        val DEFAULT_MESSAGE = stringPreferencesKey("default_message_template")
        val ALL_CLEAR_MESSAGE = stringPreferencesKey("all_clear_template")
        val DEFAULT_GRACE = intPreferencesKey("default_grace_minutes")
        val DEFAULT_CHALLENGE = stringPreferencesKey("default_challenge_type")
        val ALL_CLEAR_OFFER = booleanPreferencesKey("send_all_clear_offer")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour_format")
        val SMS_API_BASE_URL = stringPreferencesKey("sms_api_base_url")
    }

    val preferencesFlow: Flow<AppPreferences> = context.wakePactDataStore.data.map { prefs ->
        AppPreferences(
            defaultMessageTemplate = prefs[Keys.DEFAULT_MESSAGE]
                ?: AppPreferences.DEFAULT_ALERT_TEMPLATE,
            allClearTemplate = prefs[Keys.ALL_CLEAR_MESSAGE]
                ?: AppPreferences.DEFAULT_ALL_CLEAR_TEMPLATE,
            defaultGraceMinutes = prefs[Keys.DEFAULT_GRACE] ?: 3,
            defaultChallengeType = prefs[Keys.DEFAULT_CHALLENGE] ?: ChallengeType.HOLD,
            sendAllClearOffer = prefs[Keys.ALL_CLEAR_OFFER] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
            smsApiBaseUrl = prefs[Keys.SMS_API_BASE_URL].orEmpty(),
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun updateDefaultMessage(template: String) {
        context.wakePactDataStore.edit { it[Keys.DEFAULT_MESSAGE] = template }
    }

    suspend fun updateAllClearMessage(template: String) {
        context.wakePactDataStore.edit { it[Keys.ALL_CLEAR_MESSAGE] = template }
    }

    suspend fun updateDefaultGraceMinutes(minutes: Int) {
        context.wakePactDataStore.edit { it[Keys.DEFAULT_GRACE] = minutes.coerceIn(1, 30) }
    }

    suspend fun updateDefaultChallenge(challengeType: String) {
        context.wakePactDataStore.edit { it[Keys.DEFAULT_CHALLENGE] = challengeType }
    }

    suspend fun updateSendAllClearOffer(enabled: Boolean) {
        context.wakePactDataStore.edit { it[Keys.ALL_CLEAR_OFFER] = enabled }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.wakePactDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateUse24HourFormat(use24h: Boolean) {
        context.wakePactDataStore.edit { it[Keys.USE_24_HOUR] = use24h }
    }

    suspend fun updateSmsApiBaseUrl(url: String) {
        context.wakePactDataStore.edit { it[Keys.SMS_API_BASE_URL] = url.trim().trimEnd('/') }
    }
}
