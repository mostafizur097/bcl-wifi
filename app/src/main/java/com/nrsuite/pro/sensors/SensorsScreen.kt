package com.nrsuite.pro.sensors

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun SensorsScreen(viewModel: SensorsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current

    DisposableEffect(Unit) {
        onDispose { viewModel.stopStreaming() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("sensors_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { viewModel.toggleStreaming() },
                modifier = Modifier.fillMaxWidth().testTag("toggle_sensors_stream_button")
            ) {
                Icon(
                    imageVector = if (state.isLiveStreaming) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isLiveStreaming) "Stop Live Sensor Diagnostics" else "Start Live Sensor Stream")
            }
        }

        item {
            SensorAxisCard(
                title = "Accelerometer (m/s²)",
                available = state.hasAccel,
                telemetry = state.accel,
                accent = accents.cyan
            )
        }
        item {
            SensorAxisCard(
                title = "Gyroscope (rad/s)",
                available = state.hasGyro,
                telemetry = state.gyro,
                accent = accents.lime
            )
        }
        item {
            SensorAxisCard(
                title = "Magnetometer (µT)",
                available = state.hasMag,
                telemetry = state.mag,
                accent = accents.teal
            )
        }

        item {
            CyberCard(accentBorder = accents.orange.copy(alpha = 0.5f)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Sensors, contentDescription = null, tint = accents.orange)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ESP32 HLK-LD2450 24GHz Radar", style = MaterialTheme.typography.titleSmall)
                        }
                        StatusPill("HW OPTIONAL", accents.orange)
                    }
                    Text(
                        "Hardware Requirements: Connect HLK-LD2450 TX/RX (256000 baud, 5V supply) to an ESP32-S3/C3 UART and stream 30-byte AA FF 03 00 ... 55 CC frames over NRSuite FrameType 0x07 (RADAR_FRAME) in Devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Device Sensor Inventory",
                subtitle = "${state.inventory.size} Android hardware/virtual sensors",
                accent = accents.blue
            )
        }

        items(state.inventory) { s ->
            CyberCard {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MonoTag(s.typeName, accents.cyan)
                        MonoTag("${s.powerMa} mA", accents.lime)
                    }
                    Text(
                        "Vendor: ${s.vendor} • Range: ${s.maxRange} • Res: ${s.resolution}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorAxisCard(
    title: String,
    available: Boolean,
    telemetry: Vector3Telemetry,
    accent: Color
) {
    val accents = LocalNrAccents.current
    CyberCard(accentBorder = if (available) accent.copy(alpha = 0.5f) else null) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                StatusPill(
                    label = if (available) "PRESENT" else "UNAVAILABLE",
                    color = if (available) accent else accents.danger
                )
            }
            if (available) {
                Text(
                    text = "X: %+.3f   Y: %+.3f   Z: %+.3f   |V|: %.3f".format(
                        telemetry.x,
                        telemetry.y,
                        telemetry.z,
                        telemetry.magnitude
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
        }
    }
}
