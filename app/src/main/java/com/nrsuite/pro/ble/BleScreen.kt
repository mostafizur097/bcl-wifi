package com.nrsuite.pro.ble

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
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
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
fun BleScreen(viewModel: BleViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.onPermissionsChanged() }

    Column(modifier = Modifier.fillMaxSize().testTag("ble_screen")) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Scanner (${state.devices.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("GATT (${state.gattServices.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("History (${state.history.size})") })
        }

        state.banner?.let { msg ->
            CyberCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), accentBorder = accents.blue) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.dismissBanner() }) { Text("OK") }
                }
            }
        }

        if (!state.hasPermissions) {
            Column(modifier = Modifier.padding(16.dp)) {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_wifi_ble,
                    title = "Bluetooth LE Permissions Required",
                    description = "Grant Bluetooth Scan and Connect permissions to discover nearby BLE peripherals and inspect GATT services.",
                    action = {
                        Button(
                            onClick = { permLauncher.launch(PermissionHelper.requiredBlePermissions()) },
                            modifier = Modifier.testTag("grant_ble_permission_button")
                        ) {
                            Text("Grant BLE Permissions")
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { viewModel.toggleScan() },
                                modifier = Modifier.weight(1f).testTag("ble_scan_button")
                            ) {
                                Icon(
                                    imageVector = if (state.isScanning) Icons.Filled.Stop else Icons.Filled.BluetoothSearching,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (state.isScanning) "Stop BLE Scan" else "Start BLE Scan")
                            }
                            StatusPill(
                                label = if (state.bluetoothEnabled) "BT ON" else "BT OFF",
                                color = if (state.bluetoothEnabled) accents.lime else accents.danger
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search BLE name, MAC, manufacturer...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true
                        )
                    }

                    if (state.devices.isEmpty()) {
                        item {
                            CyberEmptyState(
                                illustrationRes = R.drawable.img_empty_wifi_ble,
                                title = if (state.isScanning) "Listening for BLE Advertisements..." else "No BLE Devices Discovered",
                                description = "Start BLE Scan to capture passive advertisements, RSSI levels, tracker beacons, and connectable GATT peripherals."
                            )
                        }
                    } else {
                        items(state.devices, key = { it.address }) { dev ->
                            CyberCard(accentBorder = if (dev.trackerAlert != null) accents.orange else null) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${dev.address} • ${dev.vendor}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            SignalBars(rssiDbm = dev.rssi, accent = accents.blue)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("${dev.rssi} dBm", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }

                                    Text(
                                        text = "Mfg: ${dev.manufacturerInfo}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accents.cyan
                                    )
                                    if (dev.serviceUuids.isNotEmpty()) {
                                        Text(
                                            text = "UUIDs: ${dev.serviceUuids.joinToString(", ")}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (dev.trackerAlert != null) {
                                        StatusPill(label = "TRACKER ALERT: ${dev.trackerAlert}", color = accents.orange)
                                    }
                                    if (dev.isConnectable) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.connectAndDiscoverGatt(dev)
                                                selectedTab = 1
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.Link, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Inspect GATT Services")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        CyberCard(accentBorder = if (state.connectedAddress != null) accents.lime else null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("GATT Connection", style = MaterialTheme.typography.titleSmall)
                                    Text(state.gattStatus, style = MaterialTheme.typography.bodySmall, color = accents.cyan)
                                }
                                if (state.connectedAddress != null) {
                                    OutlinedButton(onClick = { viewModel.disconnectGatt() }) {
                                        Icon(Icons.Filled.LinkOff, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Disconnect")
                                    }
                                }
                            }
                        }
                    }

                    if (state.gattServices.isEmpty()) {
                        item {
                            CyberCard {
                                Text(
                                    "Select a connectable BLE device from Scanner and tap Inspect GATT Services to enumerate characteristics.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(state.gattServices, key = { it.uuid }) { svc ->
                            CyberCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(svc.name, style = MaterialTheme.typography.titleSmall, color = accents.cyan)
                                    Text(svc.uuid, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                    svc.characteristics.forEach { ch ->
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(ch.uuid, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                                    MonoTag(text = ch.propertiesLabel, color = accents.teal)
                                                }
                                                if (ch.readable) {
                                                    OutlinedButton(onClick = { viewModel.readCharacteristic(svc.uuid, ch.uuid) }) {
                                                        Text("Read")
                                                    }
                                                }
                                            }
                                            ch.valueHex?.let { hex ->
                                                Text("HEX: $hex", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = accents.lime)
                                            }
                                            ch.valueUtf8?.let { txt ->
                                                Text("UTF8: $txt", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                            }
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "BLE Device History",
                            subtitle = "Persisted in local Room database",
                            accent = accents.teal,
                            trailing = {
                                IconButton(onClick = { viewModel.clearHistory() }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear BLE history", tint = accents.danger)
                                }
                            }
                        )
                    }
                    items(state.history, key = { it.address }) { hist ->
                        CyberCard(accentBorder = if (hist.isTrackerAlert) accents.orange else null) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(hist.name, style = MaterialTheme.typography.titleSmall)
                                    MonoTag("Seen ${hist.seenCount}x", accents.cyan)
                                }
                                Text(hist.address, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                                Text("Last RSSI: ${hist.lastRssi} dBm • ${hist.manufacturerInfo}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (hist.isTrackerAlert && hist.trackerHint.isNotBlank()) {
                                    StatusPill(hist.trackerHint, accents.orange)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
