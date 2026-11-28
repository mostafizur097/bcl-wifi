package com.nrsuite.pro.wifiscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.CyberEmptyState
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.SignalBars
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun WiFiScannerScreen(viewModel: WiFiScannerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.onPermissionsUpdated() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wifi_scanner_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { viewModel.scanNetworks() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wifi_scanner_scan_button")
                ) {
                    Icon(Icons.Filled.Radar, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isScanning) "Scanning..." else "Scan Networks")
                }
                OutlinedButton(
                    onClick = { viewModel.refreshConnectivityNetworks() },
                    modifier = Modifier.testTag("wifi_scanner_refresh_cm_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh ConnectivityManager")
                }
            }
        }

        state.statusMessage?.let { msg ->
            item {
                CyberCard(accentBorder = accents.cyan) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.dismissMessage() }) { Text("OK") }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "ConnectivityManager Interfaces",
                subtitle = "${state.connectivityNetworks.size} active OS network(s)",
                accent = accents.teal
            )
        }

        if (state.connectivityNetworks.isEmpty()) {
            item {
                CyberCard {
                    Text(
                        text = "No active ConnectivityManager networks reported by Android OS.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(state.connectivityNetworks, key = { it.networkId + it.interfaceName }) { net ->
                CyberCard(accentBorder = if (net.isActiveDefault) accents.lime else accents.teal.copy(alpha = 0.5f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Wifi, contentDescription = null, tint = accents.cyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = net.ssid ?: "${net.transportLabel} (${net.interfaceName})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Interface: ${net.interfaceName} • ${net.transportLabel}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusPill(
                                label = if (net.isActiveDefault) "DEFAULT" else if (net.isValidatedInternet) "VALIDATED" else "LOCAL",
                                color = if (net.isValidatedInternet) accents.lime else accents.orange
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MonoTag("↓ ${net.downstreamKbps / 1000} Mbps", accents.cyan)
                            MonoTag("↑ ${net.upstreamKbps / 1000} Mbps", accents.blue)
                            if (net.isUnmetered) MonoTag("Unmetered", accents.lime)
                            if (net.hasCaptivePortal) MonoTag("Captive Portal", accents.orange)
                        }

                        net.bssid?.let { bssid ->
                            Text(
                                text = "BSSID: $bssid • ${net.rssiDbm ?: 0} dBm • ${net.frequencyMhz ?: 0} MHz • ${net.linkSpeedMbps ?: 0} Mbps",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = accents.cyan
                            )
                        }
                        if (net.ipAddresses.isNotEmpty()) {
                            Text(
                                text = "IP: ${net.ipAddresses.joinToString(", ")}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (net.dnsServers.isNotEmpty()) {
                            Text(
                                text = "DNS: ${net.dnsServers.joinToString(", ")}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Available Wi-Fi Networks",
                subtitle = "${state.scannedNetworks.size} nearby access point(s)",
                accent = accents.cyan
            )
        }

        if (!state.hasPermission) {
            item {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_wifi_ble,
                    title = "Grant Wi-Fi Scan Permissions",
                    description = "Android requires Fine Location / Nearby Wi-Fi Devices permission to display nearby SSIDs and BSSIDs alongside ConnectivityManager interfaces.",
                    action = {
                        Button(
                            onClick = { permissionLauncher.launch(PermissionHelper.requiredWifiScanPermissions()) },
                            modifier = Modifier.testTag("wifi_scanner_grant_perm_button")
                        ) {
                            Text("Grant Permissions")
                        }
                    }
                )
            }
        } else {
            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search SSID, BSSID, vendor, security...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "2.4 GHz", "5 GHz").forEach { band ->
                        FilterChip(
                            selected = state.selectedBand == band,
                            onClick = { viewModel.setBandFilter(band) },
                            label = { Text(band) }
                        )
                    }
                }
            }

            if (state.scannedNetworks.isEmpty()) {
                item {
                    CyberEmptyState(
                        illustrationRes = R.drawable.img_empty_wifi_ble,
                        title = "No Nearby Networks Found",
                        description = if (!state.locationEnabled) {
                            "Enable Android system Location toggle and tap Scan Networks."
                        } else {
                            "Tap Scan Networks above to query available 2.4 GHz and 5 GHz Wi-Fi access points."
                        }
                    )
                }
            } else {
                items(state.scannedNetworks, key = { it.bssid + it.frequencyMhz }) { ap ->
                    CyberCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ap.ssid, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${ap.bssid} • ${ap.vendor}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SignalBars(rssiDbm = ap.rssiDbm, accent = accents.cyan)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${ap.rssiDbm} dBm",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MonoTag("${ap.bandLabel} Ch ${ap.channel}", accents.cyan)
                                MonoTag("${ap.frequencyMhz} MHz", accents.blue)
                                StatusPill(
                                    label = ap.securityLabel,
                                    color = if (ap.securityLabel == "Open" || ap.securityLabel == "WEP") accents.danger else accents.teal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
