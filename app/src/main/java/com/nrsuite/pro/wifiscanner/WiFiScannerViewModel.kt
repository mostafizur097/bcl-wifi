package com.nrsuite.pro.wifiscanner

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.oui.OuiLookup
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConnectivityNetworkEntry(
    val networkId: String,
    val interfaceName: String,
    val transportLabel: String,
    val ssid: String?,
    val bssid: String?,
    val rssiDbm: Int?,
    val frequencyMhz: Int?,
    val linkSpeedMbps: Int?,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val ipAddresses: List<String>,
    val dnsServers: List<String>,
    val isValidatedInternet: Boolean,
    val isUnmetered: Boolean,
    val hasCaptivePortal: Boolean,
    val isActiveDefault: Boolean
)

data class ScannedWifiNetwork(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val bandLabel: String,
    val channel: Int,
    val securityLabel: String,
    val vendor: String
)

data class WiFiScannerUiState(
    val hasPermission: Boolean = false,
    val locationEnabled: Boolean = false,
    val wifiEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val selectedBand: String = "ALL", // ALL, 2.4 GHz, 5 GHz
    val connectivityNetworks: List<ConnectivityNetworkEntry> = emptyList(),
    val scannedNetworks: List<ScannedWifiNetwork> = emptyList(),
    val statusMessage: String? = null
)

class WiFiScannerViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val connectivityEntries = MutableStateFlow<List<ConnectivityNetworkEntry>>(emptyList())
    private val rawScanResults = MutableStateFlow<List<ScanResult>>(emptyList())
    private val isScanning = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val selectedBand = MutableStateFlow("ALL")
    private val statusMessage = MutableStateFlow<String?>(null)
    private val permissionTick = MutableStateFlow(0)

    private var callbackRegistered = false

    private val wifiNetworkCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onAvailable(network: Network) = refreshConnectivityNetworks()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                refreshConnectivityNetworks()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
                refreshConnectivityNetworks()
            override fun onLost(network: Network) = refreshConnectivityNetworks()
        }
    } else {
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshConnectivityNetworks()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                refreshConnectivityNetworks()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
                refreshConnectivityNetworks()
            override fun onLost(network: Network) = refreshConnectivityNetworks()
        }
    }

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            isScanning.value = false
            loadScanResults()
            refreshConnectivityNetworks()
            val updated = intent?.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false) ?: false
            statusMessage.value = if (updated) {
                "ConnectivityManager & Wi-Fi scan updated."
            } else {
                "OS scan throttle active; showing latest cached network list."
            }
        }
    }

    val uiState: StateFlow<WiFiScannerUiState> = combine(
        connectivityEntries,
        rawScanResults,
        isScanning,
        searchQuery,
        selectedBand,
        statusMessage,
        permissionTick
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val cmList = values[0] as List<ConnectivityNetworkEntry>
        @Suppress("UNCHECKED_CAST")
        val rawResults = values[1] as List<ScanResult>
        val scanning = values[2] as Boolean
        val query = values[3] as String
        val band = values[4] as String
        val msg = values[5] as String?

        val mapped = rawResults.map { sr -> mapScanResult(sr) }
            .sortedByDescending { it.rssiDbm }
            .filter { ap ->
                val bandOk = band == "ALL" || ap.bandLabel == band
                val queryOk = query.isBlank() ||
                    ap.ssid.contains(query, ignoreCase = true) ||
                    ap.bssid.contains(query, ignoreCase = true) ||
                    ap.vendor.contains(query, ignoreCase = true) ||
                    ap.securityLabel.contains(query, ignoreCase = true)
                bandOk && queryOk
            }

        WiFiScannerUiState(
            hasPermission = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions()),
            locationEnabled = PermissionHelper.isLocationServiceEnabled(context),
            wifiEnabled = try { wifiManager?.isWifiEnabled == true } catch (_: Exception) { false },
            isScanning = scanning,
            searchQuery = query,
            selectedBand = band,
            connectivityNetworks = cmList,
            scannedNetworks = mapped,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WiFiScannerUiState()
    )

    init {
        registerConnectivityCallback()
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(scanReceiver, filter)
        }
        refreshConnectivityNetworks()
        loadScanResults()
    }

    fun onPermissionsUpdated() {
        permissionTick.value++
        refreshConnectivityNetworks()
        loadScanResults()
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setBandFilter(band: String) {
        selectedBand.value = band
    }

    fun dismissMessage() {
        statusMessage.value = null
    }

    @SuppressLint("MissingPermission")
    fun scanNetworks() {
        permissionTick.value++
        refreshConnectivityNetworks()

        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())) {
            statusMessage.value = "Grant Location / Nearby Wi-Fi permissions to scan nearby access points."
            return
        }
        if (!PermissionHelper.isLocationServiceEnabled(context)) {
            statusMessage.value = "Enable system Location toggle to allow Wi-Fi BSSID/SSID scanning."
            return
        }
        val wm = wifiManager
        if (wm == null || !wm.isWifiEnabled) {
            statusMessage.value = "Wi-Fi is disabled. Enable Wi-Fi to scan nearby networks."
            return
        }

        isScanning.value = true
        @Suppress("DEPRECATION")
        val started = wm.startScan()
        loadScanResults()

        viewModelScope.launch {
            container.loggingRepository.log(
                LogCategory.WIFI,
                LogLevel.INFO,
                "WiFiScanner refreshed ConnectivityManager (${connectivityEntries.value.size} OS nets) & scan (${rawScanResults.value.size} APs)"
            )
            container.loggingRepository.recordSession(
                sessionType = "WIFI_SCANNER",
                targetName = "${connectivityEntries.value.size} OS / ${rawScanResults.value.size} RF",
                status = if (started) "SCANNING" else "CACHED"
            )
        }

        if (!started) {
            isScanning.value = false
            statusMessage.value = "ConnectivityManager refreshed; OS scan rate-limited so cached APs are shown."
        }
    }

    private fun registerConnectivityCallback() {
        val cm = connectivityManager ?: return
        if (callbackRegistered) return
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(request, wifiNetworkCallback)
            callbackRegistered = true
        } catch (_: Exception) {
        }
    }

    fun refreshConnectivityNetworks() {
        val cm = connectivityManager ?: return
        try {
            val active = cm.activeNetwork
            @Suppress("DEPRECATION")
            val networks = cm.allNetworks.toList()
            val hasLocPerm = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())

            val entries = networks.mapNotNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@mapNotNull null
                val linkProps = cm.getLinkProperties(net)

                val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val transport = when {
                    isWifi -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Other"
                }

                val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    caps.transportInfo as? WifiInfo
                } else if (isWifi && hasLocPerm) {
                    @Suppress("DEPRECATION")
                    wifiManager?.connectionInfo
                } else {
                    null
                }

                val cleanSsid = wifiInfo?.ssid
                    ?.removePrefix("\"")
                    ?.removeSuffix("\"")
                    ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }

                ConnectivityNetworkEntry(
                    networkId = net.toString(),
                    interfaceName = linkProps?.interfaceName ?: transport.lowercase(),
                    transportLabel = transport,
                    ssid = cleanSsid,
                    bssid = wifiInfo?.bssid?.takeIf { it != "02:00:00:00:00:00" }?.uppercase(),
                    rssiDbm = wifiInfo?.rssi?.takeIf { it > -127 },
                    frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
                    linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
                    downstreamKbps = caps.linkDownstreamBandwidthKbps,
                    upstreamKbps = caps.linkUpstreamBandwidthKbps,
                    ipAddresses = linkProps?.linkAddresses?.mapNotNull { it.address?.hostAddress }.orEmpty(),
                    dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty(),
                    isValidatedInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                    isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                    hasCaptivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
                    isActiveDefault = net == active
                )
            }.sortedByDescending { it.transportLabel == "Wi-Fi" }

            connectivityEntries.value = entries
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadScanResults() {
        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())) return
        try {
            rawScanResults.value = wifiManager?.scanResults.orEmpty()
        } catch (_: SecurityException) {
        }
    }

    private fun mapScanResult(sr: ScanResult): ScannedWifiNetwork {
        @Suppress("DEPRECATION")
        val rawSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.removePrefix("\"")?.removeSuffix("\"")
        } else {
            sr.SSID
        }
        val ssid = rawSsid?.takeIf { it.isNotBlank() } ?: "<Hidden SSID>"
        val bssid = (sr.BSSID ?: "00:00:00:00:00:00").uppercase()
        val freq = sr.frequency
        val band = when {
            freq in 2400..2500 -> "2.4 GHz"
            freq in 4900..5900 -> "5 GHz"
            freq in 5925..7125 -> "6 GHz"
            else -> "Other"
        }
        return ScannedWifiNetwork(
            ssid = ssid,
            bssid = bssid,
            rssiDbm = sr.level,
            frequencyMhz = freq,
            bandLabel = band,
            channel = freqToChannel(freq),
            securityLabel = classifySecurity(sr.capabilities.orEmpty()),
            vendor = OuiLookup.lookupVendor(bssid)
        )
    }

    private fun classifySecurity(caps: String): String = when {
        caps.contains("SAE", ignoreCase = true) && caps.contains("PSK", ignoreCase = true) -> "WPA2/WPA3"
        caps.contains("SAE", ignoreCase = true) -> "WPA3-SAE"
        caps.contains("EAP", ignoreCase = true) -> "Enterprise"
        caps.contains("WPA2", ignoreCase = true) -> "WPA2-PSK"
        caps.contains("WPA", ignoreCase = true) -> "WPA-PSK"
        caps.contains("WEP", ignoreCase = true) -> "WEP"
        else -> "Open"
    }

    private fun freqToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    override fun onCleared() {
        super.onCleared()
        if (callbackRegistered) {
            try { connectivityManager?.unregisterNetworkCallback(wifiNetworkCallback) } catch (_: Exception) {}
        }
        try { context.unregisterReceiver(scanReceiver) } catch (_: Exception) {}
    }
}
