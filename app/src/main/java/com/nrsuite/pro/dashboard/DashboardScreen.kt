package com.nrsuite.pro.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.navigation.NrRoute
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill
import com.nrsuite.pro.ui.components.TelemetryMetricCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DashboardModuleCardSpec(
    val title: String,
    val subtitle: String,
    val statusBadge: String,
    val icon: ImageVector,
    val accent: Color,
    val route: NrRoute,
    val testTag: String
)

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigate: (NrRoute) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val t = state.telemetry
    val accents = LocalNrAccents.current
    val caps = t.capabilities

    val coreModules = listOf(
        DashboardModuleCardSpec(
            title = "WiFi Analysis",
            subtitle = t.wifiRssiDbm?.let { "${t.wifiConnectedSsid} ($it dBm)" } ?: t.wifiConnectedSsid,
            statusBadge = if (t.wifiEnabled) "2.4 / 5 GHz" else "Wi-Fi Off",
            icon = Icons.Filled.Wifi,
            accent = accents.cyan,
            route = NrRoute.Wifi,
            testTag = "dashboard_card_wifi_analysis"
        ),
        DashboardModuleCardSpec(
            title = "WiFi Scanner",
            subtitle = "ConnectivityManager interfaces & live available AP list",
            statusBadge = t.transportLabel,
            icon = Icons.Filled.Radar,
            accent = accents.blue,
            route = NrRoute.WiFiScanner,
            testTag = "dashboard_card_wifi_scanner"
        ),
        DashboardModuleCardSpec(
            title = "ESP32 Management",
            subtitle = t.esp32Summary,
            statusBadge = if (t.esp32UsbCount > 0) "${t.esp32UsbCount} Connected" else "${t.usbDevicesCount} USB",
            icon = Icons.Filled.DeveloperBoard,
            accent = accents.teal,
            route = NrRoute.Devices,
            testTag = "dashboard_card_esp32_management"
        ),
        DashboardModuleCardSpec(
            title = "Terminal",
            subtitle = "Ed25519 / RSA Keystore SSH & strict host verification",
            statusBadge = if (caps?.hasKeystore == true) "Keystore Ready" else "SSH Client",
            icon = Icons.Filled.Terminal,
            accent = accents.lime,
            route = NrRoute.Terminal,
            testTag = "dashboard_card_terminal"
        ),
        DashboardModuleCardSpec(
            title = "Security Tools",
            subtitle = "PCAP Inspector, IR Library, Firmware & Sensors",
            statusBadge = "5 Modules",
            icon = Icons.Filled.Security,
            accent = accents.orange,
            route = NrRoute.Tools,
            testTag = "dashboard_card_security_tools"
        )
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_cyber_banner),
                    contentDescription = "NRSuite PRO RF command banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE60B0F17),
                                    Color(0xAA0B0F17),
                                    Color(0x550B0F17)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(
                                label = "PASSIVE LAB ACTIVE",
                                color = accents.lime
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            MonoTag(text = "UP ${t.uptimeFormatted}", color = accents.cyan)
                        }
                        Text(
                            text = "NRSuite PRO",
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Wireless Intelligence. Secure Connectivity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB8C7E0)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refreshTelemetry() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("dashboard_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh telemetry",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader(
                title = "Core Command Modules",
                subtitle = "Select a workspace module",
                accent = accents.cyan
            )
        }

        items(coreModules, key = { it.title }) { module ->
            DashboardModuleGridCard(
                spec = module,
                onClick = { onNavigate(module.route) }
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader(
                title = "Live Radio & Connectivity",
                subtitle = "Real-time Android hardware state",
                accent = accents.blue
            )
        }

        item {
            TelemetryMetricCard(
                label = "BLE Stack",
                value = if (!t.bleSupported) "N/A" else if (t.bleEnabled) "Ready" else "Off",
                detail = if (t.bleEnabled) "GATT & Scanner armed" else "Enable Bluetooth",
                icon = Icons.Filled.Bluetooth,
                accent = if (t.bleEnabled) accents.blue else accents.orange,
                modifier = Modifier.clickable { onNavigate(NrRoute.Ble) }
            )
        }

        item {
            TelemetryMetricCard(
                label = "Internet",
                value = if (t.internetAvailable) "Online" else "Offline",
                detail = "Transport: ${t.transportLabel}",
                icon = Icons.Filled.Public,
                accent = if (t.internetAvailable) accents.lime else accents.orange
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            CyberCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Memory,
                                contentDescription = "Device specs",
                                tint = accents.blue
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${caps?.deviceManufacturer ?: "Android"} ${caps?.deviceModel ?: ""}",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        MonoTag(
                            text = "${caps?.androidVersion ?: ""} (API ${caps?.sdkInt ?: 0})",
                            color = accents.cyan
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (t.batteryCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                                contentDescription = "Battery telemetry",
                                tint = if (t.batteryPercent > 20) accents.lime else accents.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Battery ${t.batteryPercent}% • ${"%.1f".format(t.batteryTempC)}°C • ${t.batteryVoltageMv} mV",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader(
                title = "Module Availability",
                subtitle = "Detected device & OS hardware capabilities",
                accent = accents.teal
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            CyberCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CapabilityRow("Wi-Fi 2.4 / 5 GHz", caps?.hasWifi == true, if (caps?.supports5GhzWifi == true) "Dual-Band" else "2.4 GHz", accents.cyan)
                    CapabilityRow("Bluetooth Low Energy", caps?.hasBluetoothLe == true, if (caps?.hasBluetoothLe == true) "Supported" else "Unavailable", accents.blue)
                    CapabilityRow("USB Host OTG (ESP32)", caps?.hasUsbHost == true, if (caps?.hasUsbHost == true) "Supported" else "No USB Host", accents.teal)
                    CapabilityRow("Consumer IR Emitter", caps?.hasConsumerIr == true, if (caps?.hasConsumerIr == true) "Built-in IR" else "Needs ESP32 IR", accents.orange)
                    CapabilityRow("On-Device Sensors", (caps?.totalSensorsCount ?: 0) > 0, "${caps?.totalSensorsCount ?: 0} Sensors", accents.lime)
                    CapabilityRow("Android Keystore AES", caps?.hasKeystore == true, if (caps?.hasKeystore == true) "Hardware/OS Ready" else "Unavailable", accents.magenta)
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader(
                title = "Recent Runtime Logs",
                subtitle = "${state.recentLogs.size} latest events",
                accent = accents.magenta,
                trailing = {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = accents.cyan,
                        modifier = Modifier
                            .clickable { onNavigate(NrRoute.Logs) }
                            .padding(8.dp)
                    )
                }
            )
        }

        if (state.recentLogs.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CyberCard {
                    Text(
                        text = "No runtime events recorded yet. Run a Wi-Fi scan, BLE scan, PCAP inspection, or connect an ESP32 node.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(
                items = state.recentLogs,
                key = { it.id },
                span = { GridItemSpan(maxLineSpan) }
            ) { log ->
                CyberCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val badgeColor = when (log.level) {
                            "ERROR" -> accents.danger
                            "WARN" -> accents.orange
                            "DEBUG" -> accents.blue
                            else -> accents.teal
                        }
                        MonoTag(text = log.category, color = badgeColor)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.message,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatShortTime(log.timestamp),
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

@Composable
private fun DashboardModuleGridCard(
    spec: DashboardModuleCardSpec,
    onClick: () -> Unit
) {
    CyberCard(
        modifier = Modifier
            .heightIn(min = 154.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(spec.testTag),
        accentBorder = spec.accent.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = spec.accent.copy(alpha = 0.16f)
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = spec.title,
                        tint = spec.accent,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(22.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open ${spec.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = spec.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(
                label = spec.statusBadge,
                color = spec.accent
            )
        }
    }
}

@Composable
private fun CapabilityRow(
    name: String,
    available: Boolean,
    badge: String,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = name, style = MaterialTheme.typography.bodyMedium)
        StatusPill(
            label = badge,
            color = if (available) accent else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatShortTime(ts: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))
}
