package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "connectro_settings")

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val lowDataKey = booleanPreferencesKey("low_data_mode")
    private val backgroundSyncKey = booleanPreferencesKey("background_notifications_enabled")
    private val lastEmailKey = stringPreferencesKey("last_signed_in_email")
    private val rememberedEmailsKey = stringSetPreferencesKey("remembered_registered_emails")

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    val lowDataModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[lowDataKey] ?: false
    }

    val backgroundNotificationsFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[backgroundSyncKey] ?: true
    }

    val lastSignedInEmailFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[lastEmailKey] ?: ""
    }

    val rememberedEmailsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[rememberedEmailsKey] ?: emptySet()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }

    suspend fun setLowDataMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[lowDataKey] = enabled
        }
    }

    suspend fun setBackgroundNotifications(enabled: Boolean) {
        com.example.notifications.ConnectroLiveSyncManager.setBackgroundSyncEnabled(context, enabled)
        context.dataStore.edit { prefs ->
            prefs[backgroundSyncKey] = enabled
        }
    }

    suspend fun rememberRegisteredEmail(email: String) {
        val clean = email.trim().lowercase()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[lastEmailKey] = clean
            val current = prefs[rememberedEmailsKey] ?: emptySet()
            prefs[rememberedEmailsKey] = current + clean
        }
    }

    suspend fun removeRememberedEmail(email: String) {
        val clean = email.trim().lowercase()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            if (prefs[lastEmailKey] == clean) {
                prefs[lastEmailKey] = ""
            }
            val current = prefs[rememberedEmailsKey] ?: emptySet()
            prefs[rememberedEmailsKey] = current - clean
        }
    }

    suspend fun isEmailRememberedLocally(email: String): Boolean {
        val clean = email.trim().lowercase()
        return rememberedEmailsFlow.first().contains(clean)
    }
}
