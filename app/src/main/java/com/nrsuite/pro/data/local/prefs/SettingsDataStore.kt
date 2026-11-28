package com.nrsuite.pro.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nrsuite.pro.core.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nrSuiteDataStore: DataStore<Preferences> by preferencesDataStore(name = "nrsuite_settings")

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.OBSIDIAN,
    val dynamicColor: Boolean = false,
    val terminalFontSizeSp: Int = 13,
    val logRetentionDays: Int = 14,
    val autoWorkManagerEnabled: Boolean = true,
    val bleTrackerAlertsEnabled: Boolean = true,
    val wifiPassiveAlertsEnabled: Boolean = true,
    val esp32HeartbeatIntervalSec: Int = 5
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val TERMINAL_FONT_SP = intPreferencesKey("terminal_font_sp")
        val LOG_RETENTION_DAYS = intPreferencesKey("log_retention_days")
        val AUTO_WORK_MANAGER = booleanPreferencesKey("auto_work_manager")
        val BLE_TRACKER_ALERTS = booleanPreferencesKey("ble_tracker_alerts")
        val WIFI_PASSIVE_ALERTS = booleanPreferencesKey("wifi_passive_alerts")
        val ESP32_HEARTBEAT_SEC = intPreferencesKey("esp32_heartbeat_sec")
    }

    val settingsFlow: Flow<AppSettings> = context.nrSuiteDataStore.data.map { prefs ->
        val modeName = prefs[Keys.THEME_MODE] ?: AppThemeMode.OBSIDIAN.name
        val mode = AppThemeMode.entries.find { it.name == modeName } ?: AppThemeMode.OBSIDIAN
        AppSettings(
            themeMode = mode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            terminalFontSizeSp = (prefs[Keys.TERMINAL_FONT_SP] ?: 13).coerceIn(10, 22),
            logRetentionDays = (prefs[Keys.LOG_RETENTION_DAYS] ?: 14).coerceIn(1, 90),
            autoWorkManagerEnabled = prefs[Keys.AUTO_WORK_MANAGER] ?: true,
            bleTrackerAlertsEnabled = prefs[Keys.BLE_TRACKER_ALERTS] ?: true,
            wifiPassiveAlertsEnabled = prefs[Keys.WIFI_PASSIVE_ALERTS] ?: true,
            esp32HeartbeatIntervalSec = (prefs[Keys.ESP32_HEARTBEAT_SEC] ?: 5).coerceIn(2, 30)
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.nrSuiteDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.nrSuiteDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setTerminalFontSizeSp(sizeSp: Int) {
        context.nrSuiteDataStore.edit { it[Keys.TERMINAL_FONT_SP] = sizeSp.coerceIn(10, 22) }
    }

    suspend fun setLogRetentionDays(days: Int) {
        context.nrSuiteDataStore.edit { it[Keys.LOG_RETENTION_DAYS] = days.coerceIn(1, 90) }
    }

    suspend fun setAutoWorkManagerEnabled(enabled: Boolean) {
        context.nrSuiteDataStore.edit { it[Keys.AUTO_WORK_MANAGER] = enabled }
    }

    suspend fun setBleTrackerAlertsEnabled(enabled: Boolean) {
        context.nrSuiteDataStore.edit { it[Keys.BLE_TRACKER_ALERTS] = enabled }
    }

    suspend fun setWifiPassiveAlertsEnabled(enabled: Boolean) {
        context.nrSuiteDataStore.edit { it[Keys.WIFI_PASSIVE_ALERTS] = enabled }
    }

    suspend fun setEsp32HeartbeatIntervalSec(seconds: Int) {
        context.nrSuiteDataStore.edit { it[Keys.ESP32_HEARTBEAT_SEC] = seconds.coerceIn(2, 30) }
    }
}
