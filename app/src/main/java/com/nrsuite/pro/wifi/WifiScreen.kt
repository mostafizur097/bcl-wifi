package com.nrsuite.pro.wifi

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
fun WifiScreen(viewModel: WifiViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.onPermissionsChanged() }

    val reportExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportReportToUri(it) } }

    Column(modifier = Modifier.fillMaxSize().testTag("wifi_screen")) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Recon (${state.networks.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Channels") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Defense (${state.trustedNetworks.size})") })
        }

        state.statusBanner?.let { banner ->
            CyberCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                accentBorder = accents.cyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.dismissBanner() }) { Text("OK") }
                }
            }
        }

        if (!state.hasPermission) {
            Column(modifier = Modifier.padding(16.dp)) {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_wifi_ble,
                    title = "Wi-Fi Scan Permissions Needed",
                    description = "Android requires Fine Location / Nearby Wi-Fi Devices permission to passively inspect SSIDs, BSSIDs, and channels.",
                    action = {
                        Button(
                            onClick = { permLauncher.launch(PermissionHelper.requiredWifiScanPermissions()) },
                            modifier = Modifier.testTag("grant_wifi_permission_button")
                        ) {
                            Text("Grant Wi-Fi Permissions")
                        }
                    }
                )
            }
            return
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.startScan() },
                                modifier = Modifier.weight(1f).testTag("wifi_scan_button")
                            ) {
                                Icon(Icons.Filled.Radar, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (state.isScanning) "Scanning..." else "Passive Scan")
                            }
                            OutlinedButton(
                                onClick = { reportExporter.launch("nrsuite_wifi_report_${System.currentTimeMillis()}.json") },
                                modifier = Modifier.testTag("wifi_export_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export")
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Filter SSID, BSSID, OUI vendor, WPA3...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ALL", "2.4GHz", "5GHz").forEach { band ->
                                FilterChip(
                                    selected = state.bandFilter == band,
                                    onClick = { viewModel.setBandFilter(band) },
                                    label = { Text(band) }
                                )
                            }
                        }
                    }

                    if (state.compareSelection.size == 2) {
                        item {
                            val a = state.compareSelection[0]
                            val b = state.compareSelection[1]
                            CyberCard(accentBorder = accents.blue) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SectionHeader("Network Comparison", accent = accents.blue)
                                    Text("${a.ssid} vs ${b.ssid}", style = MaterialTheme.typography.titleSmall)
                                    Text("Signal: ${a.rssiDbm} dBm vs ${b.rssiDbm} dBm", style = MaterialTheme.typography.bodySmall)
                                    Text("Channel: Ch ${a.channel} (${a.channelWidthMhz}MHz) vs Ch ${b.channel} (${b.channelWidthMhz}MHz)", style = MaterialTheme.typography.bodySmall)
                                    Text("Security: ${a.securitySummary} vs ${b.securitySummary}", style = MaterialTheme.typography.bodySmall)
                                    Text("Vendor: ${a.vendor} vs ${b.vendor}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    if (state.networks.isEmpty()) {
                        item {
                            CyberEmptyState(
                                illustrationRes = R.drawable.img_empty_wifi_ble,
                                title = "No Wi-Fi Networks Visible",
                                description = if (!state.locationEnabled) {
                                    "Turn on system Location toggle in Quick Settings, then run Passive Scan."
                                } else {
                                    "Tap Passive Scan to query nearby 2.4 GHz and 5 GHz access points."
                                }
                            )
                        }
                    } else {
                        items(state.networks, key = { it.bssid + it.frequencyMhz }) { ap ->
                            WifiApCard(
                                ap = ap,
                                isCompared = state.compareSelection.any { it.bssid == ap.bssid },
                                onToggleCompare = { viewModel.toggleCompare(ap) },
                                onTrust = { viewModel.trustNetwork(ap) }
                            )
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "2.4 GHz Channel Density (Ch 1–13)",
                            subtitle = "Identify overlapping non-1/6/11 congestion",
                            accent = accents.cyan
                        )
                    }
                    item {
                        CyberCard {
                            Column(modifier = Modifier.padding(16.dp)) {
                                val maxCount = (state.channelHistogram24.values.maxOrNull() ?: 1).coerceAtLeast(1)
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                ) {
                                    val barWidth = size.width / 15f
                                    for (ch in 1..13) {
                                        val count = state.channelHistogram24[ch] ?: 0
                                        val ratio = count.toFloat() / maxCount.toFloat()
                                        val h = (size.height - 20f) * ratio
                                        val x = ch * barWidth
                                        val barColor = if (ch in listOf(1, 6, 11)) accents.cyan else accents.orange
                                        drawRoundRect(
                                            color = barColor,
                                            topLeft = Offset(x, size.height - h - 4f),
                                            size = Size(barWidth * 0.65f, h.coerceAtLeast(4f)),
                                            cornerRadius = CornerRadius(6f, 6f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = state.channelHistogram24.entries.filter { it.value > 0 }
                                        .joinToString("  ") { "Ch${it.key}:${it.value}" }
                                        .ifBlank { "Run a Wi-Fi scan to populate channel occupancy." },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    item {
                        SectionHeader(
                            title = "5 GHz Channel Occupancy",
                            accent = accents.teal
                        )
                    }
                    item {
                        CyberCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (state.channelHistogram5.isEmpty()) {
                                    Text("No 5 GHz channels observed yet.", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    state.channelHistogram5.entries.sortedBy { it.key }.forEach { (ch, count) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Channel $ch", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodyMedium)
                                            StatusPill("$count AP(s)", accents.teal)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Passive Wi-Fi Defense & Baseline",
                            subtitle = "Zero-disruption Rogue AP & WPS assessment",
                            accent = accents.lime
                        )
                    }
                    item {
                        val flagged = state.networks.filter { it.defenseAlerts.isNotEmpty() }
                        CyberCard(accentBorder = if (flagged.isNotEmpty()) accents.orange else accents.lime) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (flagged.isNotEmpty()) Icons.Filled.Warning else Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = if (flagged.isNotEmpty()) accents.orange else accents.lime
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${flagged.size} AP(s) with security advisories",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = "Mark your authorized APs as Trusted in Recon. If another radio broadcasts the same SSID with a different BSSID or weaker encryption, NRSuite PRO raises a passive alert.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        CyberCard(accentBorder = accents.blue.copy(alpha = 0.5f)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("WPS & Configuration Security Guide", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "• Prefer WPA3-SAE or WPA2-PSK (AES/CCMP) with strong passphrases.\n" +
                                        "• Disable WPS (Wi-Fi Protected Setup) on routers to prevent external 8-digit PIN weaknesses.\n" +
                                        "• Avoid Open or WEP networks for sensitive administration.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader("Trusted BSSID Baseline", accent = accents.cyan)
                    }

                    if (state.trustedNetworks.isEmpty()) {
                        item {
                            CyberCard {
                                Text(
                                    "No trusted networks saved yet. Tap Trust on any verified AP in the Recon tab.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(state.trustedNetworks, key = { it.id }) { tn ->
                            CyberCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tn.ssid, style = MaterialTheme.typography.titleSmall)
                                        Text(tn.expectedBssid, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = accents.cyan)
                                        Text("${tn.expectedSecurity} • ${tn.vendor}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { viewModel.removeTrusted(tn.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove trusted AP", tint = accents.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiApCard(
    ap: WifiApRecord,
    isCompared: Boolean,
    onToggleCompare: () -> Unit,
    onTrust: () -> Unit
) {
    val accents = LocalNrAccents.current
    val border = when {
        ap.defenseAlerts.any { it.startsWith("ROGUE") } -> accents.danger
        ap.isTrustedMatch -> accents.lime
        ap.defenseAlerts.isNotEmpty() -> accents.orange
        else -> null
    }
    CyberCard(accentBorder = border) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Text("${ap.rssiDbm} dBm", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoTag(text = "${ap.bandLabel} Ch ${ap.channel}", color = accents.cyan)
                MonoTag(text = "${ap.channelWidthMhz}MHz", color = accents.blue)
                StatusPill(
                    label = ap.securitySummary,
                    color = if (ap.securitySummary.contains("Open") || ap.securitySummary.contains("WEP")) accents.danger else accents.teal
                )
                if (ap.hasWps) StatusPill(label = "WPS", color = accents.orange)
            }

            if (ap.defenseAlerts.isNotEmpty()) {
                ap.defenseAlerts.forEach { alert ->
                    Text(
                        text = "⚠ $alert",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (alert.startsWith("ROGUE")) accents.danger else accents.orange
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTrust, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (ap.isTrustedMatch) "Trusted" else "Trust AP")
                }
                OutlinedButton(onClick = onToggleCompare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CompareArrows, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isCompared) "Selected" else "Compare")
                }
            }
        }
    }
}
