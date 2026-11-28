package com.nrsuite.pro.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.model.AppThemeMode
import com.nrsuite.pro.core.model.HardwareCapabilities
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.core.work.PeriodicHealthWorker
import com.nrsuite.pro.data.local.prefs.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val capabilities: HardwareCapabilities? = null,
    val wifiPermGranted: Boolean = false,
    val blePermGranted: Boolean = false,
    val locationServiceEnabled: Boolean = false
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val systemCheckTrigger = MutableStateFlow(0)

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settingsDataStore.settingsFlow,
        systemCheckTrigger
    ) { settings, _ ->
        SettingsUiState(
            settings = settings,
            capabilities = HardwareCapabilities.detect(context),
            wifiPermGranted = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions()),
            blePermGranted = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredBlePermissions()),
            locationServiceEnabled = PermissionHelper.isLocationServiceEnabled(context)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        systemCheckTrigger.value++
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { container.settingsDataStore.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settingsDataStore.setDynamicColor(enabled) }
    }

    fun setTerminalFontSize(sp: Int) {
        viewModelScope.launch { container.settingsDataStore.setTerminalFontSizeSp(sp) }
    }

    fun setAutoWorkManager(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsDataStore.setAutoWorkManagerEnabled(enabled)
            PeriodicHealthWorker.syncSchedule(context, enabled)
        }
    }

    fun setBleTrackerAlerts(enabled: Boolean) {
        viewModelScope.launch { container.settingsDataStore.setBleTrackerAlertsEnabled(enabled) }
    }

    fun setWifiPassiveAlerts(enabled: Boolean) {
        viewModelScope.launch { container.settingsDataStore.setWifiPassiveAlertsEnabled(enabled) }
    }

    fun setHeartbeatInterval(seconds: Int) {
        viewModelScope.launch { container.settingsDataStore.setEsp32HeartbeatIntervalSec(seconds) }
    }

    fun setLogRetentionDays(days: Int) {
        viewModelScope.launch { container.settingsDataStore.setLogRetentionDays(days) }
    }
}
