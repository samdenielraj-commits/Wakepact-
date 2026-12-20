package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
    val defaultChallengeType: String = ChallengeType.HOLD,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val use24HourFormat: Boolean = false,
)

class SettingsPreferences(private val context: Context) {
    private object Keys {
        val DEFAULT_CHALLENGE = stringPreferencesKey("default_challenge_type")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour_format")
    }

    val preferencesFlow: Flow<AppPreferences> = context.wakePactDataStore.data.map { prefs ->
        AppPreferences(
            defaultChallengeType = prefs[Keys.DEFAULT_CHALLENGE] ?: ChallengeType.HOLD,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun updateDefaultChallenge(challengeType: String) {
        context.wakePactDataStore.edit { it[Keys.DEFAULT_CHALLENGE] = challengeType }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.wakePactDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateUse24HourFormat(use24h: Boolean) {
        context.wakePactDataStore.edit { it[Keys.USE_24_HOUR] = use24h }
    }
}
