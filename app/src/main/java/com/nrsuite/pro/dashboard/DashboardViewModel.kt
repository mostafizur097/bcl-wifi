package com.nrsuite.pro.dashboard

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.model.HardwareCapabilities
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.data.local.db.RuntimeLogEntity
import com.nrsuite.pro.data.local.db.SessionHistoryEntity
import com.nrsuite.pro.domain.esp32.NrSuiteEspProtocol
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DashboardTelemetry(
    val wifiEnabled: Boolean = false,
    val wifiConnectedSsid: String = "Disconnected",
    val wifiRssiDbm: Int? = null,
    val bleSupported: Boolean = false,
    val bleEnabled: Boolean = false,
    val internetAvailable: Boolean = false,
    val transportLabel: String = "Offline",
    val usbDevicesCount: Int = 0,
    val esp32UsbCount: Int = 0,
    val esp32Summary: String = "No ESP32 USB node",
    val batteryPercent: Int = 0,
    val batteryCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val uptimeFormatted: String = "00:00:00",
    val capabilities: HardwareCapabilities? = null
)

data class DashboardUiState(
    val telemetry: DashboardTelemetry = DashboardTelemetry(),
    val recentLogs: List<RuntimeLogEntity> = emptyList(),
    val recentSessions: List<SessionHistoryEntity> = emptyList()
)

class DashboardViewModel(private val container: AppContainer) : ViewModel() {
    private val context: Context = container.appContext
    private val telemetryFlow = MutableStateFlow(readTelemetry())

    val uiState: StateFlow<DashboardUiState> = combine(
        telemetryFlow,
        container.loggingRepository.recentLogs,
        container.loggingRepository.sessions
    ) { telemetry, logs, sessions ->
        DashboardUiState(
            telemetry = telemetry,
            recentLogs = logs.take(8),
            recentSessions = sessions.take(5)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState(telemetry = readTelemetry())
    )

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshTelemetry()
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(usbReceiver, filter)
        }

        viewModelScope.launch {
            while (isActive) {
                telemetryFlow.value = readTelemetry()
                delay(1500)
            }
        }
    }

    fun refreshTelemetry() {
        telemetryFlow.value = readTelemetry()
    }

    override fun onCleared() {
        super.onCleared()
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Exception) {
        }
    }

    private fun readTelemetry(): DashboardTelemetry {
        val caps = HardwareCapabilities.detect(context)

        // Connectivity & Internet
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val netCaps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val internet = netCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            netCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transport = when {
            netCaps == null -> "Offline"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            netCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }

        // WiFi status
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = try { wifiMgr?.isWifiEnabled == true } catch (_: Exception) { false }
        var ssid = if (wifiEnabled) "Not associated" else "Wi-Fi Disabled"
        var rssi: Int? = null
        if (wifiEnabled && netCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            if (PermissionHelper.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
                @Suppress("DEPRECATION")
                val info = wifiMgr?.connectionInfo
                if (info != null && info.networkId != -1) {
                    ssid = info.ssid?.removePrefix("\"")?.removeSuffix("\"")?.takeIf {
                        it.isNotBlank() && it != "<unknown ssid>"
                    } ?: "Associated Wi-Fi"
                    rssi = info.rssi
                }
            } else {
                ssid = "Associated (Grant Location for SSID)"
            }
        }

        // BLE status
        val btMgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAdapter = btMgr?.adapter
        val bleEnabled = btAdapter?.isEnabled == true

        // USB & ESP32 status
        val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val usbDevices = try { usbMgr?.deviceList?.values?.toList().orEmpty() } catch (_: Exception) { emptyList() }
        val espDevices = usbDevices.filter { dev ->
            dev.vendorId in setOf(0x303A, 0x10C4, 0x1A86, 0x0403, 0x067B)
        }
        val espSummary = if (espDevices.isEmpty()) {
            if (caps.hasUsbHost) "Ready — connect ESP32 via USB-C OTG" else "USB Host unsupported"
        } else {
            val first = espDevices.first()
            NrSuiteEspProtocol.identifyUsbChip(first.vendorId, first.productId)
        }

        // Battery
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val voltage = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        // App uptime
        val elapsedSec = ((SystemClock.elapsedRealtime() - container.appStartElapsedMs) / 1000L).coerceAtLeast(0L)
        val hrs = elapsedSec / 3600
        val mins = (elapsedSec % 3600) / 60
        val secs = elapsedSec % 60
        val uptimeStr = "%02d:%02d:%02d".format(hrs, mins, secs)

        return DashboardTelemetry(
            wifiEnabled = wifiEnabled,
            wifiConnectedSsid = ssid,
            wifiRssiDbm = rssi,
            bleSupported = caps.hasBluetoothLe,
            bleEnabled = bleEnabled,
            internetAvailable = internet,
            transportLabel = transport,
            usbDevicesCount = usbDevices.size,
            esp32UsbCount = espDevices.size,
            esp32Summary = espSummary,
            batteryPercent = pct,
            batteryCharging = charging,
            batteryTempC = tempTenths / 10f,
            batteryVoltageMv = voltage,
            uptimeFormatted = uptimeStr,
            capabilities = caps
        )
    }
}
