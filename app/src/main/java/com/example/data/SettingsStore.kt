package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "sunkita_prefs")

data class ClinicalSettings(
    val autoSyncOnWifi: Boolean = true,
    val hideLabsOnPdf: Boolean = true,
    val defaultEquation: String = "ICMR-NIN 2020",
    val lastSyncLabel: String = "Today, 09:15 AM",
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_wifi")
        val HIDE_LABS = booleanPreferencesKey("hide_labs_pdf")
        val EQUATION = stringPreferencesKey("default_equation")
        val LAST_SYNC = stringPreferencesKey("last_sync_label")
    }

    val settings: Flow<ClinicalSettings> = context.settingsDataStore.data.map { prefs ->
        ClinicalSettings(
            autoSyncOnWifi = prefs[Keys.AUTO_SYNC] ?: true,
            hideLabsOnPdf = prefs[Keys.HIDE_LABS] ?: true,
            defaultEquation = prefs[Keys.EQUATION] ?: "ICMR-NIN 2020",
            lastSyncLabel = prefs[Keys.LAST_SYNC] ?: "Today, 09:15 AM",
        )
    }

    suspend fun setAutoSync(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setHideLabs(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HIDE_LABS] = enabled }
    }

    suspend fun setDefaultEquation(equation: String) {
        context.settingsDataStore.edit { it[Keys.EQUATION] = equation }
    }

    suspend fun setLastSyncLabel(label: String) {
        context.settingsDataStore.edit { it[Keys.LAST_SYNC] = label }
    }
}
