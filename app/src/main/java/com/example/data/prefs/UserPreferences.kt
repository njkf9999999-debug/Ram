package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.linkupDataStore by preferencesDataStore(name = "linkup_prefs")

class UserPreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val languageKey = stringPreferencesKey("language_code")

    val themeModeFlow: Flow<ThemeMode> = context.linkupDataStore.data.map { prefs ->
        ThemeMode.fromString(prefs[themeKey])
    }

    val languageFlow: Flow<String> = context.linkupDataStore.data.map { prefs ->
        prefs[languageKey] ?: "en"
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.linkupDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setLanguage(langCode: String) {
        context.linkupDataStore.edit { prefs ->
            prefs[languageKey] = langCode
        }
    }
}
