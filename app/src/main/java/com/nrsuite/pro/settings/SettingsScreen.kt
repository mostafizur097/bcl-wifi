package com.nrsuite.pro.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.core.model.AppThemeMode
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val accents = LocalNrAccents.current
    val context = LocalContext.current

    val wifiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshPermissions() }

    val blePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshPermissions() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Appearance & Themes",
                subtitle = "Choose your preferred console palette",
                accent = accents.cyan
            )
        }

        item {
            CyberCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setThemeMode(mode) }
                                .padding(vertical = 8.dp, horizontal = 6.dp)
                                .testTag("theme_option_${mode.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (settings.themeMode == AppThemeMode.SYSTEM) {
                        SwitchRow(
                            title = "Material You Dynamic Color",
                            subtitle = "Use Android 12+ wallpaper-derived accents in System mode",
                            checked = settings.dynamicColor,
                            onCheckedChange = viewModel::setDynamicColor
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Terminal & Telemetry",
                accent = accents.lime
            )
        }

        item {
            CyberCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "SSH Terminal Font Size: ${settings.terminalFontSizeSp} sp",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = settings.terminalFontSizeSp.toFloat(),
                        onValueChange = { viewModel.setTerminalFontSize(it.roundToInt()) },
                        valueRange = 10f..20f,
                        steps = 9
                    )

                    Text(
                        text = "ESP32 Heartbeat Interval: ${settings.esp32HeartbeatIntervalSec}s",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = settings.esp32HeartbeatIntervalSec.toFloat(),
                        onValueChange = { viewModel.setHeartbeatInterval(it.roundToInt()) },
                        valueRange = 2f..20f,
                        steps = 17
                    )

                    Text(
                        text = "Log Retention Window: ${settings.logRetentionDays} days",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = settings.logRetentionDays.toFloat(),
                        onValueChange = { viewModel.setLogRetentionDays(it.roundToInt()) },
                        valueRange = 1f..60f
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Defense & Background Jobs",
                accent = accents.blue
            )
        }

        item {
            CyberCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow(
                        title = "Passive Wi-Fi Defense Alerts",
                        subtitle = "Flag BSSID mismatches & insecure APs against Trusted List",
                        checked = settings.wifiPassiveAlertsEnabled,
                        onCheckedChange = viewModel::setWifiPassiveAlerts
                    )
                    SwitchRow(
                        title = "BLE Tracker Privacy Alerts",
                        subtitle = "Highlight known beacon tracker signatures in passive scans",
                        checked = settings.bleTrackerAlertsEnabled,
                        onCheckedChange = viewModel::setBleTrackerAlerts
                    )
                    SwitchRow(
                        title = "WorkManager Log Maintenance",
                        subtitle = "Prune expired logs every 12h automatically",
                        checked = settings.autoWorkManagerEnabled,
                        onCheckedChange = viewModel::setAutoWorkManager
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Permissions & Compliance",
                subtitle = "Least-privilege runtime permissions",
                accent = accents.orange
            )
        }

        item {
            CyberCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionStatusRow("Wi-Fi Scan & Location", state.wifiPermGranted)
                    PermissionStatusRow("Bluetooth / BLE Scan & Connect", state.blePermGranted)
                    PermissionStatusRow("System Location Toggle", state.locationServiceEnabled)

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { wifiPermLauncher.launch(PermissionHelper.requiredWifiScanPermissions()) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Grant Wi-Fi") }
                        Button(
                            onClick = { blePermLauncher.launch(PermissionHelper.requiredBlePermissions()) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Grant BLE") }
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Android App Settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
    val accents = LocalNrAccents.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        StatusPill(
            label = if (granted) "GRANTED" else "REQUIRED",
            color = if (granted) accents.lime else accents.orange
        )
    }
}
