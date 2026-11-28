package com.nrsuite.pro.firmware

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.nrsuite.pro.domain.firmware.EspTargetChip
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.CyberEmptyState
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun FirmwareScreen(viewModel: FirmwareViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current

    val firmwarePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.inspectFirmwareUri(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("firmware_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Target ESP32 Architecture", accent = accents.lime)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EspTargetChip.entries) { chip ->
                    FilterChip(
                        selected = state.selectedTarget == chip,
                        onClick = { viewModel.selectTargetChip(chip) },
                        label = { Text(chip.name.replace("_", "-")) }
                    )
                }
            }
        }

        item {
            CyberCard(accentBorder = if (state.bootloaderStatus.detected) accents.lime else accents.orange) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("USB Bootloader Detection", style = MaterialTheme.typography.titleSmall)
                        StatusPill(
                            label = if (state.bootloaderStatus.detected) "DETECTED" else "STANDBY",
                            color = if (state.bootloaderStatus.detected) accents.lime else accents.orange
                        )
                    }
                    Text(
                        state.bootloaderStatus.deviceSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { viewModel.checkUsbBootloader() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-check USB Bootloader")
                    }
                }
            }
        }

        item {
            Button(
                onClick = { firmwarePicker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth().testTag("select_firmware_button")
            ) {
                Icon(Icons.Filled.FileOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Select Firmware Image (.bin / .uf2 / .elf)")
            }
        }

        if (state.isInspecting) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        state.errorMessage?.let { err ->
            item {
                CyberCard(accentBorder = accents.danger) {
                    Text(err, color = accents.danger, modifier = Modifier.padding(14.dp))
                }
            }
        }

        val insp = state.inspection
        if (insp == null) {
            item {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_devices_esp,
                    title = "No Firmware Image Loaded",
                    description = "Select an ESP32 .bin, .uf2, or .elf image to verify its magic header, SHA-256 checksum, app descriptor version, and chip compatibility."
                )
            }
        } else {
            item {
                val ok = insp.isValidFormat && insp.isCompatibleWithSelectedTarget
                CyberCard(accentBorder = if (ok) accents.lime else accents.danger) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(insp.fileName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Icon(
                                imageVector = if (ok) Icons.Filled.Verified else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (ok) accents.lime else accents.danger
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MonoTag(insp.format, accents.cyan)
                            MonoTag("${insp.fileSizeBytes} B", accents.blue)
                        }
                        Text(
                            "SHA-256:\n${insp.sha256Hex}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = accents.cyan
                        )
                        Text(
                            insp.compatibilityNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ok) accents.lime else accents.danger
                        )
                        insp.appProjectName?.let { proj ->
                            Text(
                                "App: $proj v${insp.appVersion ?: "?"} • ${insp.idfVersion ?: ""} (${insp.compileTimestamp ?: ""})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (insp.entryPointHex != null) {
                            Text(
                                "Entry: ${insp.entryPointHex} • Segments: ${insp.segmentCount ?: "-"} • SPI: ${insp.spiMode ?: "-"}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (ok) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = state.userConfirmedFlashGate,
                                    onCheckedChange = viewModel::setFlashConfirmed
                                )
                                Text(
                                    "I verified SHA-256 & target (${state.selectedTarget.displayName}, offset ${state.selectedTarget.defaultFlashOffsetHex})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (state.userConfirmedFlashGate && state.bootloaderStatus.detected) {
                                StatusPill("Pre-flight flash gate satisfied (use esptool / ESP-ROM SLIP on host)", accents.lime)
                            }
                        }
                    }
                }
            }
        }

        item {
            CyberCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bootloader & Recovery Guidance", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "• ESP32-S2/S3/C3/C5 USB-CDC: Hold BOOT (GPIO0/GPIO9), press & release RESET, then release BOOT to enter ROM download mode.\n" +
                            "• Never flash an image when the Chip ID or SHA-256 does not match your build artifact.\n" +
                            "• Use 115200 baud fallback if 460800/921600 fails on long OTG cables.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
