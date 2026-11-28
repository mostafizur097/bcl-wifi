package com.nrsuite.pro.storage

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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StorageScreen(viewModel: StorageViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    var pendingDelete by remember { mutableStateOf<ManagedFileItem?>(null) }
    var pendingExportItem by remember { mutableStateOf<ManagedFileItem?>(null) }
    var importTargetFolder by remember { mutableStateOf("pcap") }

    val safImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFileToFolder(it, importTargetFolder) } }

    val safExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val item = pendingExportItem
        pendingExportItem = null
        if (uri != null && item != null) {
            viewModel.exportFileToSaf(item, uri)
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Managed File?") },
            text = { Text("Permanently remove '${item.name}' (${item.sizeBytes} bytes) from ${item.folder}/?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteFile(item)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("storage_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.banner?.let { msg ->
            item {
                CyberCard(accentBorder = accents.lime) {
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
            CyberCard(accentBorder = accents.blue.copy(alpha = 0.5f)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("SAF Workspace Manager", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${state.files.size} file(s) • ${state.totalWorkspaceBytes / 1024} KB used",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh workspace")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                importTargetFolder = if (state.selectedFolder == "ALL") "pcap" else state.selectedFolder
                                safImporter.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.weight(1f).testTag("storage_import_button")
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import via SAF")
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "pcap", "firmware", "reports", "exports", "ir")) { folder ->
                    FilterChip(
                        selected = state.selectedFolder == folder,
                        onClick = { viewModel.selectFolder(folder) },
                        label = { Text(folder.uppercase()) }
                    )
                }
            }
        }

        if (state.usbStorageNodes.isNotEmpty()) {
            item { SectionHeader("USB Mass Storage Detected", accent = accents.teal) }
            items(state.usbStorageNodes, key = { it.deviceName }) { usb ->
                CyberCard(accentBorder = accents.teal) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Usb, contentDescription = null, tint = accents.teal)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(usb.productName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "VID 0x%04X PID 0x%04X • %s".format(usb.vendorId, usb.productId, usb.deviceName),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        if (state.files.isEmpty()) {
            item {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_pcap_files,
                    title = "Workspace Folder Empty",
                    description = "Import PCAP captures, ESP32 firmware binaries, Flipper .ir libraries, or reports using Android Storage Access Framework (zero broad storage permissions required)."
                )
            }
        } else {
            items(state.files, key = { it.absolutePath }) { file ->
                CyberCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.name, style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonoTag("${file.folder}/", accents.cyan)
                                    StatusPill("${file.sizeBytes} B", accents.blue)
                                }
                            }
                            Row {
                                IconButton(onClick = {
                                    pendingExportItem = file
                                    safExporter.launch(file.name)
                                }) {
                                    Icon(Icons.Filled.Download, contentDescription = "Export file", tint = accents.lime)
                                }
                                IconButton(onClick = { pendingDelete = file }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete file", tint = accents.danger)
                                }
                            }
                        }
                        Text(
                            "SHA-256 (prefix): ${file.sha256Short}… • Modified ${formatFileDate(file.lastModifiedMs)}",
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

private fun formatFileDate(ms: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
}
