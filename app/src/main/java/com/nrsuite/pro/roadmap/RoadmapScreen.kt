package com.nrsuite.pro.roadmap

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

private data class RoadmapMilestone(
    val version: String,
    val title: String,
    val accentIndex: Int,
    val features: List<Pair<String, String>>
)

@Composable
fun RoadmapScreen() {
    val accents = LocalNrAccents.current
    val palette = listOf(accents.cyan, accents.teal, accents.blue, accents.lime)

    val milestones = listOf(
        RoadmapMilestone(
            version = "Version 1.0",
            title = "Core Toolkit",
            accentIndex = 0,
            features = listOf(
                "Live Telemetry Dashboard" to "WiFi, BLE, Internet, USB/ESP32, Battery, Uptime & Capability Matrix",
                "Wi-Fi Reconnaissance" to "Real 2.4/5 GHz scan, SSID/BSSID, RSSI, Channel, Security & Trusted List",
                "BLE Scanner & GATT" to "Device scanner, RSSI, Manufacturer hex, Service & Characteristic viewer",
                "Offline PCAP Inspector" to "Binary PCAP/PCAPNG validation, protocol dissection & report export",
                "Privacy-Safe Runtime Logs" to "Room persistence, search, filtering, JSON/CSV SAF export"
            )
        ),
        RoadmapMilestone(
            version = "Version 1.1",
            title = "ESP32 Integration",
            accentIndex = 1,
            features = listOf(
                "USB Host Serial Engine" to "Auto-discovery for ESP32 / S2 / S3 / C3 / C5 + CP210x / CH340 / FTDI",
                "BLE UART Telemetry" to "Nordic UART Service (NUS) wireless telemetry & device status",
                "Framed Protocol & Auth" to "0xAA55 CRC16-CCITT framing with HMAC-SHA256 challenge-response",
                "Heartbeat & Recovery" to "Automated heartbeat keepalive & exponential backoff reconnection"
            )
        ),
        RoadmapMilestone(
            version = "Version 1.2",
            title = "Passive Security Analysis",
            accentIndex = 2,
            features = listOf(
                "Passive Rogue AP Review" to "Trusted BSSID comparison & downgrade detection without active interference",
                "IEEE OUI Vendor Lookup" to "Offline MAC OUI vendor resolution & randomized MAC detection",
                "Channel Congestion Chart" to "2.4 GHz & 5 GHz channel density analysis & network comparison",
                "PCAP & Wi-Fi Reports" to "Offline security review, WPS education & SAF report export"
            )
        ),
        RoadmapMilestone(
            version = "Version 1.3",
            title = "Advanced Hardware & SSH Tools",
            accentIndex = 3,
            features = listOf(
                "IR Library & Flipper .ir" to "Import Flipper .ir files, browse/favorite remotes, ConsumerIR / ESP32 IR",
                "Firmware Verification" to "SHA-256 checksum, ESP32 header & esp_app_desc_t parsing, USB bootloader check",
                "Sensors & LD2450 Radar" to "Live Accelerometer/Gyro/Mag + HLK-LD2450 24GHz mmWave target decoder",
                "Secure SSH Terminal" to "Ed25519/RSA via Android Keystore, strict host-key verification & multi-session tabs"
            )
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("roadmap_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "NRSuite PRO Delivery Roadmap",
                subtitle = "Versions 1.0 → 1.3 Architecture & Module Status",
                accent = accents.cyan
            )
        }

        items(milestones) { milestone ->
            val accent: Color = palette[milestone.accentIndex % palette.size]
            CyberCard(accentBorder = accent.copy(alpha = 0.6f)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = milestone.version,
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                            Text(
                                text = milestone.title,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        StatusPill(label = "IMPLEMENTED", color = accents.lime)
                    }

                    milestone.features.forEach { (name, desc) ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = accent,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            CyberCard(accentBorder = accents.orange.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = "Hardware note",
                        tint = accents.orange
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Hardware-Dependent Features", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "ESP32 USB Serial, Bootloader detection, IR transmission without built-in phone blaster, and HLK-LD2450 24GHz radar require compatible physical hardware. All unsupported features are detected dynamically and never simulated.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
