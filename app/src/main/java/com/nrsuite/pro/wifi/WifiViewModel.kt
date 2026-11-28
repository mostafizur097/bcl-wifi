package com.nrsuite.pro.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.oui.OuiLookup
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.data.local.db.TrustedNetworkEntity
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WifiApRecord(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val bandLabel: String,
    val channel: Int,
    val channelWidthMhz: Int,
    val capabilitiesRaw: String,
    val securitySummary: String,
    val hasWps: Boolean,
    val vendor: String,
    val defenseAlerts: List<String> = emptyList(),
    val isTrustedMatch: Boolean = false
)

@Serializable
data class WifiOfflineReport(
    val generatedAtEpochMs: Long,
    val totalNetworks: Int,
    val band24Count: Int,
    val band5Count: Int,
    val alertsCount: Int,
    val networks: List<WifiApRecord>
)

data class WifiUiState(
    val hasPermission: Boolean = false,
    val locationEnabled: Boolean = false,
    val wifiEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val bandFilter: String = "ALL", // ALL, 2.4GHz, 5GHz
    val networks: List<WifiApRecord> = emptyList(),
    val trustedNetworks: List<TrustedNetworkEntity> = emptyList(),
    val compareSelection: List<WifiApRecord> = emptyList(),
    val channelHistogram24: Map<Int, Int> = emptyMap(),
    val channelHistogram5: Map<Int, Int> = emptyMap(),
    val statusBanner: String? = null
)

class WifiViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val json = Json { prettyPrint = true }

    private val rawScanResults = MutableStateFlow<List<ScanResult>>(emptyList())
    private val isScanning = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val bandFilter = MutableStateFlow("ALL")
    private val compareSelection = MutableStateFlow<List<WifiApRecord>>(emptyList())
    private val statusBanner = MutableStateFlow<String?>(null)
    private val permRefresh = MutableStateFlow(0)

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val updated = intent?.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false) ?: false
            isScanning.value = false
            loadCachedScanResults()
            if (!updated) {
                statusBanner.value = "Android OS scan throttle active (4 scans / 2 min limit). Showing latest cached OS results."
            } else {
                statusBanner.value = "Wi-Fi scan completed cleanly."
            }
        }
    }

    val uiState: StateFlow<WifiUiState> = combine(
        rawScanResults,
        container.trustedNetworkRepository.trustedNetworks,
        isScanning,
        searchQuery,
        bandFilter,
        compareSelection,
        statusBanner,
        permRefresh
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val results = values[0] as List<ScanResult>
        @Suppress("UNCHECKED_CAST")
        val trusted = values[1] as List<TrustedNetworkEntity>
        val scanning = values[2] as Boolean
        val query = values[3] as String
        val band = values[4] as String
        @Suppress("UNCHECKED_CAST")
        val compare = values[5] as List<WifiApRecord>
        val banner = values[6] as String?

        val hasPerm = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())
        val locOn = PermissionHelper.isLocationServiceEnabled(context)
        val wifiOn = try { wifiManager?.isWifiEnabled == true } catch (_: Exception) { false }

        val mapped = results.map { sr -> mapScanResult(sr, trusted) }
            .sortedByDescending { it.rssiDbm }

        val hist24 = (1..13).associateWith { ch ->
            mapped.count { it.bandLabel == "2.4 GHz" && it.channel == ch }
        }
        val hist5 = mapped.filter { it.bandLabel == "5 GHz" && it.channel > 0 }
            .groupingBy { it.channel }
            .eachCount()

        val filtered = mapped.filter { ap ->
            val bandOk = when (band) {
                "2.4GHz" -> ap.bandLabel == "2.4 GHz"
                "5GHz" -> ap.bandLabel == "5 GHz"
                else -> true
            }
            val queryOk = query.isBlank() ||
                ap.ssid.contains(query, ignoreCase = true) ||
                ap.bssid.contains(query, ignoreCase = true) ||
                ap.vendor.contains(query, ignoreCase = true) ||
                ap.securitySummary.contains(query, ignoreCase = true)
            bandOk && queryOk
        }

        WifiUiState(
            hasPermission = hasPerm,
            locationEnabled = locOn,
            wifiEnabled = wifiOn,
            isScanning = scanning,
            searchQuery = query,
            bandFilter = band,
            networks = filtered,
            trustedNetworks = trusted,
            compareSelection = compare,
            channelHistogram24 = hist24,
            channelHistogram5 = hist5,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WifiUiState()
    )

    init {
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(scanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(scanReceiver, filter)
        }
        loadCachedScanResults()
    }

    fun onPermissionsChanged() {
        permRefresh.value++
        loadCachedScanResults()
    }

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setBandFilter(b: String) { bandFilter.value = b }
    fun dismissBanner() { statusBanner.value = null }

    fun toggleCompare(ap: WifiApRecord) {
        val cur = compareSelection.value.toMutableList()
        val existingIdx = cur.indexOfFirst { it.bssid == ap.bssid }
        if (existingIdx >= 0) {
            cur.removeAt(existingIdx)
        } else {
            if (cur.size >= 2) cur.removeAt(0)
            cur.add(ap)
        }
        compareSelection.value = cur
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        permRefresh.value++
        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())) {
            statusBanner.value = "Grant Location & Nearby Wi-Fi permissions to read scan results."
            return
        }
        if (!PermissionHelper.isLocationServiceEnabled(context)) {
            statusBanner.value = "Enable system Location toggle — Android requires it for Wi-Fi BSSID/SSID scans."
            return
        }
        val wm = wifiManager
        if (wm == null || !wm.isWifiEnabled) {
            statusBanner.value = "Wi-Fi adapter is disabled or unavailable."
            return
        }
        isScanning.value = true
        @Suppress("DEPRECATION")
        val started = wm.startScan()
        loadCachedScanResults()
        viewModelScope.launch {
            container.loggingRepository.log(
                LogCategory.WIFI,
                LogLevel.INFO,
                if (started) "Passive Wi-Fi scan triggered" else "Wi-Fi scan throttled by OS; read cached results"
            )
            container.loggingRepository.recordSession(
                sessionType = "WIFI_SCAN",
                targetName = "${rawScanResults.value.size} APs visible",
                status = if (started) "STARTED" else "THROTTLED"
            )
        }
        if (!started) {
            isScanning.value = false
            statusBanner.value = "OS scan rate-limited; displaying cached Wi-Fi scan table."
        }
    }

    @SuppressLint("MissingPermission")
    fun loadCachedScanResults() {
        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredWifiScanPermissions())) return
        try {
            rawScanResults.value = wifiManager?.scanResults.orEmpty()
        } catch (_: SecurityException) {
        }
    }

    fun trustNetwork(ap: WifiApRecord) {
        viewModelScope.launch {
            container.trustedNetworkRepository.addOrUpdate(
                TrustedNetworkEntity(
                    ssid = ap.ssid,
                    expectedBssid = ap.bssid.uppercase(),
                    expectedSecurity = ap.securitySummary,
                    vendor = ap.vendor,
                    notes = "Added from passive scan (Ch ${ap.channel}, ${ap.bandLabel})"
                )
            )
            container.loggingRepository.log(
                LogCategory.WIFI,
                LogLevel.INFO,
                "Trusted network saved: ${ap.ssid} (${ap.bssid})"
            )
            statusBanner.value = "Added ${ap.ssid} to Trusted Network baseline."
        }
    }

    fun addManualTrusted(ssid: String, bssid: String, security: String) {
        if (ssid.isBlank() || bssid.isBlank()) return
        viewModelScope.launch {
            container.trustedNetworkRepository.addOrUpdate(
                TrustedNetworkEntity(
                    ssid = ssid.trim(),
                    expectedBssid = bssid.trim().uppercase(),
                    expectedSecurity = security.trim(),
                    vendor = OuiLookup.lookupVendor(bssid)
                )
            )
        }
    }

    fun removeTrusted(id: Long) {
        viewModelScope.launch {
            container.trustedNetworkRepository.deleteById(id)
        }
    }

    fun exportReportToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val list = uiState.value.networks
                val report = WifiOfflineReport(
                    generatedAtEpochMs = System.currentTimeMillis(),
                    totalNetworks = list.size,
                    band24Count = list.count { it.bandLabel == "2.4 GHz" },
                    band5Count = list.count { it.bandLabel == "5 GHz" },
                    alertsCount = list.count { it.defenseAlerts.isNotEmpty() },
                    networks = list
                )
                val outJson = json.encodeToString(report)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(outJson.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Could not open export stream.")
                }
                container.loggingRepository.log(
                    LogCategory.WIFI,
                    LogLevel.INFO,
                    "Exported offline Wi-Fi report (${list.size} networks)"
                )
                statusBanner.value = "Exported offline Wi-Fi analysis report."
            } catch (e: Exception) {
                statusBanner.value = "Export failed: ${e.message}"
            }
        }
    }

    private fun mapScanResult(sr: ScanResult, trustedList: List<TrustedNetworkEntity>): WifiApRecord {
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
        val channel = freqToChannel(freq)
        val width = when (sr.channelWidth) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> 20
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
            else -> 20
        }
        val caps = sr.capabilities.orEmpty()
        val security = classifySecurity(caps)
        val hasWps = caps.contains("WPS", ignoreCase = true)
        val vendor = OuiLookup.lookupVendor(bssid)

        val alerts = mutableListOf<String>()
        if (security == "Open (Unencrypted)") alerts.add("Open network — traffic unencrypted")
        if (security.contains("WEP")) alerts.add("Deprecated WEP encryption detected")
        if (hasWps) alerts.add("WPS advertised — consider disabling PIN mode")

        var trustedMatch = false
        val matchingSsidTrusted = trustedList.filter { it.ssid.equals(ssid, ignoreCase = true) }
        if (matchingSsidTrusted.isNotEmpty()) {
            val exactBssid = matchingSsidTrusted.find { it.expectedBssid.equals(bssid, ignoreCase = true) }
            if (exactBssid == null) {
                alerts.add("ROGUE AP REVIEW: SSID matches trusted baseline but BSSID ($bssid) differs!")
            } else {
                trustedMatch = true
                if (!exactBssid.expectedSecurity.equals(security, ignoreCase = true)) {
                    alerts.add("SECURITY MISMATCH: Expected ${exactBssid.expectedSecurity}, observed $security")
                }
            }
        }

        return WifiApRecord(
            ssid = ssid,
            bssid = bssid,
            rssiDbm = sr.level,
            frequencyMhz = freq,
            bandLabel = band,
            channel = channel,
            channelWidthMhz = width,
            capabilitiesRaw = caps,
            securitySummary = security,
            hasWps = hasWps,
            vendor = vendor,
            defenseAlerts = alerts,
            isTrustedMatch = trustedMatch
        )
    }

    private fun classifySecurity(caps: String): String {
        return when {
            caps.contains("SAE", ignoreCase = true) && caps.contains("PSK", ignoreCase = true) -> "WPA2/WPA3-Transition"
            caps.contains("SAE", ignoreCase = true) -> "WPA3-SAE"
            caps.contains("EAP", ignoreCase = true) -> "WPA2/WPA3-Enterprise"
            caps.contains("WPA2", ignoreCase = true) -> "WPA2-PSK"
            caps.contains("WPA", ignoreCase = true) -> "WPA-PSK"
            caps.contains("WEP", ignoreCase = true) -> "WEP (Legacy)"
            else -> "Open (Unencrypted)"
        }
    }

    private fun freqToChannel(freqMhz: Int): Int {
        return when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }
    }

    override fun onCleared() {
        super.onCleared()
        try { context.unregisterReceiver(scanReceiver) } catch (_: Exception) {}
    }
}
