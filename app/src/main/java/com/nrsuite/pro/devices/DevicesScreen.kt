package com.nrsuite.pro.devices

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Usb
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.domain.esp32.NrSuiteEspProtocol
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.CyberEmptyState
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun DevicesScreen(viewModel: DevicesViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var commandInput by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().testTag("devices_screen")) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("USB Nodes (${state.usbDevices.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Serial Monitor") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Protocol") })
        }

        state.statusBanner?.let { msg ->
            CyberCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), accentBorder = accents.orange) {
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

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        CyberCard(accentBorder = if (state.connectedDeviceName != null) accents.lime else accents.cyan) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("ESP32 Manager", style = MaterialTheme.typography.titleMedium)
                                    StatusPill(
                                        label = state.connectionState,
                                        color = if (state.connectedDeviceName != null) accents.lime else accents.orange
                                    )
                                }
                                Text(
                                    text = "Firmware: ${state.espFirmwareVersion}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accents.cyan
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonoTag("TX ${state.txBytes} B", accents.blue)
                                    MonoTag("RX ${state.rxBytes} B", accents.teal)
                                    state.lastHeartbeatAgoSec?.let {
                                        MonoTag("HB ${it}s ago", accents.lime)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.refreshUsbDevices() },
                                        modifier = Modifier.weight(1f).testTag("refresh_usb_button")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Scan USB")
                                    }
                                    if (state.connectedDeviceName != null) {
                                        OutlinedButton(onClick = { viewModel.disconnectUsb(false) }) {
                                            Icon(Icons.Filled.LinkOff, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Close")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(9600, 115200, 460800, 921600).forEach { rate ->
                                FilterChip(
                                    selected = state.baudRate == rate,
                                    onClick = { viewModel.setBaudRate(rate) },
                                    label = { Text("$rate") }
                                )
                            }
                        }
                    }

                    if (state.usbDevices.isEmpty()) {
                        item {
                            CyberEmptyState(
                                illustrationRes = R.drawable.img_empty_devices_esp,
                                title = "No ESP32 USB Hardware Detected",
                                description = "Connect an ESP32, ESP32-S2, ESP32-S3, ESP32-C3, or ESP32-C5 board via USB-C OTG cable. For wireless telemetry, pair via BLE Nordic UART in the BLE tab."
                            )
                        }
                    } else {
                        items(state.usbDevices, key = { it.deviceName }) { dev ->
                            CyberCard(accentBorder = accents.teal) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Usb, contentDescription = null, tint = accents.cyan)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.chipLabel, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "VID 0x%04X • PID 0x%04X • %s".format(dev.vendorId, dev.productId, dev.deviceName),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (dev.isBootloaderMode) {
                                        StatusPill("ESP USB Bootloader / JTAG Detected", accents.lime)
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.requestPermissionAndConnect(dev)
                                            selectedTab = 1
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(if (dev.hasPermission) "Open Serial Port" else "Grant USB & Connect")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.hexDisplayMode,
                                onClick = { viewModel.toggleHexDisplay() },
                                label = { Text(if (state.hexDisplayMode) "HEX" else "UTF-8") }
                            )
                            OutlinedButton(onClick = { viewModel.sendProtocolFrame(NrSuiteEspProtocol.FrameType.CMD_PING) }) {
                                Icon(Icons.Filled.Favorite, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PING")
                            }
                        }
                        IconButton(onClick = { viewModel.clearMonitor() }) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear monitor", tint = accents.danger)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(state.serialLines) { line ->
                            val color = when (line.direction) {
                                "TX" -> accents.lime
                                "RX" -> accents.cyan
                                else -> accents.orange
                            }
                            Text(
                                text = "[${line.timestamp}] ${line.direction}: ${line.text}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Send serial command...") },
                            singleLine = true
                        )
                        Button(onClick = {
                            viewModel.sendTextCommand(commandInput)
                            commandInput = ""
                        }) {
                            Icon(Icons.Filled.Send, contentDescription = "Send")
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
                        SectionHeader("NRSuite ESP32 Wire Protocol v1", accent = accents.cyan)
                    }
                    item {
                        CyberCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Supported Boards", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "ESP32, ESP32-S2, ESP32-S3, ESP32-C3, ESP32-C5 via USB-CDC / CP210x / CH340 / FTDI or BLE Nordic UART (6E400001-B5A3-F393-E0A9-E50E24DCCA9E).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("Binary Frame Format", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "[SYNC: 0xAA 0x55][VER: 0x01][TYPE: 1B][SEQ: 2B LE][LEN: 2B LE][PAYLOAD: N][CRC16-CCITT: 2B LE]",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accents.cyan
                                )
                                Text("Authentication & Message Types", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "0x01 HELLO • 0x02 AUTH_CHALLENGE • 0x03 AUTH_RESPONSE (HMAC-SHA256) • 0x04 HEARTBEAT • 0x05 TELEMETRY • 0x06 IR_STATUS • 0x07 RADAR_FRAME • 0x08 CMD_PING • 0x7F ACK / 0x7E NACK",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
