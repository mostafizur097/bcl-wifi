package com.nrsuite.pro.ir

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.CyberEmptyState
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun IrScreen(viewModel: IrViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    var importCategory by remember { mutableStateOf("TV") }

    val irImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFlipperIr(it, importCategory) } }

    state.pendingTransmitRequest?.let { (remote, signal) ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelTransmit() },
            title = { Text("Authorize IR Transmission") },
            text = {
                Text(
                    "Confirm authorized transmission of '${signal.name}' (${signal.protocol} @ ${signal.frequencyHz} Hz) from '${remote.name}'."
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmAuthorizedTransmit() }) {
                    Text("Authorize & Transmit")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelTransmit() }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("ir_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CyberCard(accentBorder = if (state.hasPhoneIrBlaster) accents.lime else accents.orange) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("IR Hardware Status", style = MaterialTheme.typography.titleSmall)
                        StatusPill(
                            label = if (state.hasPhoneIrBlaster) "IR EMITTER READY" else if (state.hasEsp32UsbAttached) "ESP32 USB ATTACHED" else "HARDWARE REQUIRED",
                            color = if (state.hasPhoneIrBlaster) accents.lime else accents.orange
                        )
                    }
                    Text(state.carrierRangesLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        state.statusBanner?.let { msg ->
            item {
                CyberCard(accentBorder = accents.cyan) {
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
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { irImporter.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).testTag("import_ir_button")
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Flipper .ir ($importCategory)")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("TV", "Audio", "AC", "Projector", "Custom")) { cat ->
                    FilterChip(
                        selected = importCategory == cat,
                        onClick = { importCategory = cat },
                        label = { Text("Import as: $cat") }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search IR remotes, protocols...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "FAVORITES", "TV", "Audio", "AC", "Projector", "Custom")) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.setCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (state.remotes.isEmpty()) {
            item {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_devices_esp,
                    title = "No Flipper .ir Remotes Imported",
                    description = "Import a standard Flipper Zero .ir file via Storage Access Framework to browse parsed/raw signals, carrier frequencies, and favorites.",
                    action = {
                        Button(onClick = { irImporter.launch(arrayOf("*/*")) }) {
                            Text("Import .ir File")
                        }
                    }
                )
            }
        } else {
            items(state.remotes, key = { it.id }) { remote ->
                val signals = remember(remote.rawSignalsJson) { viewModel.decodeSignals(remote) }
                CyberCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(remote.name, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonoTag(remote.category, accents.orange)
                                    MonoTag(remote.protocol, accents.cyan)
                                }
                            }
                            Row {
                                IconButton(onClick = { viewModel.toggleFavorite(remote) }) {
                                    Icon(
                                        imageVector = if (remote.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "Favorite",
                                        tint = if (remote.isFavorite) accents.lime else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteRemote(remote.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete remote", tint = accents.danger)
                                }
                            }
                        }
                        Text(remote.signalSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        signals.take(6).forEach { sig ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sig.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        if (sig.type == "raw") "RAW ${sig.frequencyHz}Hz (${sig.rawTimings.size} timings)"
                                        else "${sig.protocol} addr=${sig.address} cmd=${sig.command}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.requestTransmitAuthorization(remote, sig) },
                                    enabled = state.hasPhoneIrBlaster
                                ) {
                                    Icon(Icons.Filled.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("TX")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
