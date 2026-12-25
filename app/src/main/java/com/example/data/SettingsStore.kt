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

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class MeasurementSystem(val label: String, val shortLabel: String) {
    METRIC("Metric (cm / kg)", "cm / kg"),
    IMPERIAL("Imperial (ft-in / lb)", "ft-in / lb"),
}

data class ClinicalSettings(
    val autoSyncOnWifi: Boolean = true,
    val hideLabsOnPdf: Boolean = true,
    val defaultEquation: String = "ICMR-NIN 2020",
    val lastSyncLabel: String = "Not synced yet",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val useDynamicColor: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val lastBackupLabel: String = "Never",
    val usdaApiKey: String = "",
    val customDatasetsUrl: String = "",
    val measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
    val showMacrosOnPdfDefault: Boolean = false,
    val dietitianName: String = "",
    val dietitianDesignation: String = "",
    val dietitianPhone: String = "",
    val dietitianEmail: String = "",
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_wifi")
        val HIDE_LABS = booleanPreferencesKey("hide_labs_pdf")
        val EQUATION = stringPreferencesKey("default_equation")
        val LAST_SYNC = stringPreferencesKey("last_sync_label")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val LAST_BACKUP = stringPreferencesKey("last_backup_label")
        val USDA_API_KEY = stringPreferencesKey("usda_api_key")
        val CUSTOM_DATASETS_URL = stringPreferencesKey("custom_datasets_url")
        val MEASUREMENT_SYSTEM = stringPreferencesKey("measurement_system")
        val SHOW_MACROS_PDF = booleanPreferencesKey("show_macros_pdf_default")
        val DIETITIAN_NAME = stringPreferencesKey("dietitian_name")
        val DIETITIAN_DESIGNATION = stringPreferencesKey("dietitian_designation")
        val DIETITIAN_PHONE = stringPreferencesKey("dietitian_phone")
        val DIETITIAN_EMAIL = stringPreferencesKey("dietitian_email")
    }

    val settings: Flow<ClinicalSettings> = context.settingsDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.LIGHT
        val rawUnit = prefs[Keys.MEASUREMENT_SYSTEM] ?: MeasurementSystem.METRIC.name
        val measurement = MeasurementSystem.entries.firstOrNull { it.name == rawUnit } ?: MeasurementSystem.METRIC
        ClinicalSettings(
            autoSyncOnWifi = prefs[Keys.AUTO_SYNC] ?: true,
            hideLabsOnPdf = prefs[Keys.HIDE_LABS] ?: true,
            defaultEquation = prefs[Keys.EQUATION] ?: "ICMR-NIN 2020",
            lastSyncLabel = prefs[Keys.LAST_SYNC] ?: "Not synced yet",
            themeMode = theme,
            useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            lastBackupLabel = prefs[Keys.LAST_BACKUP] ?: "Never",
            usdaApiKey = prefs[Keys.USDA_API_KEY] ?: "",
            customDatasetsUrl = prefs[Keys.CUSTOM_DATASETS_URL] ?: "",
            measurementSystem = measurement,
            showMacrosOnPdfDefault = prefs[Keys.SHOW_MACROS_PDF] ?: false,
            dietitianName = prefs[Keys.DIETITIAN_NAME] ?: "",
            dietitianDesignation = prefs[Keys.DIETITIAN_DESIGNATION] ?: "",
            dietitianPhone = prefs[Keys.DIETITIAN_PHONE] ?: "",
            dietitianEmail = prefs[Keys.DIETITIAN_EMAIL] ?: "",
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

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setLastBackupLabel(label: String) {
        context.settingsDataStore.edit { it[Keys.LAST_BACKUP] = label }
    }

    suspend fun setUsdaApiKey(apiKey: String) {
        context.settingsDataStore.edit { it[Keys.USDA_API_KEY] = apiKey.trim() }
    }

    suspend fun setCustomDatasetsUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_DATASETS_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setMeasurementSystem(system: MeasurementSystem) {
        context.settingsDataStore.edit { it[Keys.MEASUREMENT_SYSTEM] = system.name }
    }

    suspend fun setShowMacrosOnPdfDefault(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_MACROS_PDF] = enabled }
    }

    suspend fun setDietitianProfile(name: String, designation: String, phone: String, email: String) {
        context.settingsDataStore.edit {
            it[Keys.DIETITIAN_NAME] = name.trim().take(100)
            it[Keys.DIETITIAN_DESIGNATION] = designation.trim().take(120)
            it[Keys.DIETITIAN_PHONE] = phone.trim().take(40)
            it[Keys.DIETITIAN_EMAIL] = email.trim().take(120)
        }
    }
}
