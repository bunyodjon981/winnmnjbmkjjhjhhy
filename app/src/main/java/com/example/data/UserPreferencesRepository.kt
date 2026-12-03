package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ekran_tahlil_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val MASTER_PATCHING = booleanPreferencesKey("master_patching_enabled")
        val VOLUME_SHORTCUT = booleanPreferencesKey("volume_shortcut_enabled")
        val AUTO_DOUBLE_CLICK = booleanPreferencesKey("auto_double_click_enabled")
        val LAST_BROWSER_URL = stringPreferencesKey("last_browser_url")
    }

    val isMasterPatchingEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.MASTER_PATCHING] ?: true
    }

    val isVolumeShortcutEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.VOLUME_SHORTCUT] ?: true
    }

    val isAutoDoubleClickEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_DOUBLE_CLICK] ?: true
    }

    val lastBrowserUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_BROWSER_URL] ?: DEMO_MINI_APP_URL
    }

    suspend fun setMasterPatchingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MASTER_PATCHING] = enabled }
    }

    suspend fun setVolumeShortcutEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOLUME_SHORTCUT] = enabled }
    }

    suspend fun setAutoDoubleClickEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOUBLE_CLICK] = enabled }
    }

    suspend fun setLastBrowserUrl(url: String) {
        context.dataStore.edit { it[Keys.LAST_BROWSER_URL] = url }
    }

    companion object {
        const val DEMO_MINI_APP_URL = "https://demo.ekrantahlil.local/"

        private val _serviceRunning = MutableStateFlow(false)
        val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

        fun setServiceRunning(running: Boolean) {
            _serviceRunning.value = running
        }
    }
}
