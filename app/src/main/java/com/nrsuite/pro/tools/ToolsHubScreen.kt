package com.nrsuite.pro.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.navigation.NrRoute
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

private data class ToolTileSpec(
    val route: NrRoute,
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val accentSelector: @Composable () -> Color,
    val testTag: String
)

@Composable
fun ToolsHubScreen(onNavigate: (NrRoute) -> Unit) {
    val accents = LocalNrAccents.current
    val tiles = listOf(
        ToolTileSpec(
            route = NrRoute.PcapInspector,
            title = "PCAP Inspector",
            subtitle = "Offline PCAP/PCAPNG validation, protocol statistics & metadata summary",
            badge = "OFFLINE LAB",
            icon = Icons.Filled.Analytics,
            accentSelector = { LocalNrAccents.current.cyan },
            testTag = "tool_pcap_card"
        ),
        ToolTileSpec(
            route = NrRoute.IrLibrary,
            title = "IR Remote Library",
            subtitle = "Flipper .ir import, category search, favorites & ConsumerIR/ESP32 dispatch",
            badge = "IR / FLIPPER",
            icon = Icons.Filled.SettingsRemote,
            accentSelector = { LocalNrAccents.current.orange },
            testTag = "tool_ir_card"
        ),
        ToolTileSpec(
            route = NrRoute.FirmwareManager,
            title = "Firmware Verification",
            subtitle = "SHA-256 checksums, ESP32 .bin/.uf2/.elf validation & USB bootloader check",
            badge = "ESP32 OTA/USB",
            icon = Icons.Filled.Memory,
            accentSelector = { LocalNrAccents.current.lime },
            testTag = "tool_firmware_card"
        ),
        ToolTileSpec(
            route = NrRoute.Sensors,
            title = "Sensor Diagnostics & Radar",
            subtitle = "Live Accelerometer/Gyro/Mag telemetry + ESP32 LD2450 24GHz radar parser",
            badge = "SENSORS",
            icon = Icons.Filled.Sensors,
            accentSelector = { LocalNrAccents.current.teal },
            testTag = "tool_sensors_card"
        ),
        ToolTileSpec(
            route = NrRoute.StorageBrowser,
            title = "Storage & Workspace",
            subtitle = "SAF browser for PCAPs, firmware, reports, safe delete & USB mass storage",
            badge = "SAF STORAGE",
            icon = Icons.Filled.FolderOpen,
            accentSelector = { LocalNrAccents.current.blue },
            testTag = "tool_storage_card"
        ),
        ToolTileSpec(
            route = NrRoute.Terminal,
            title = "Secure SSH Terminal",
            subtitle = "Ed25519/RSA via Android Keystore, strict host-key verification & multi-tabs",
            badge = "SSH VAULT",
            icon = Icons.Filled.Terminal,
            accentSelector = { LocalNrAccents.current.magenta },
            testTag = "tool_ssh_card"
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("tools_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Security & Hardware Toolkit",
                subtitle = "Select an offline inspection or hardware interface module",
                accent = accents.cyan
            )
        }

        items(tiles) { tile ->
            val accent = tile.accentSelector()
            CyberCard(
                modifier = Modifier
                    .clickable { onNavigate(tile.route) }
                    .testTag(tile.testTag),
                accentBorder = accent.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = tile.title,
                        tint = accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill(label = tile.badge, color = accent)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(tile.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = tile.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
