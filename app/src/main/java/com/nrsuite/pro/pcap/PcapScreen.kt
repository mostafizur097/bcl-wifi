package com.nrsuite.pro.pcap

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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

@Composable
fun PcapScreen(viewModel: PcapViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current

    val openPcapLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.inspectUri(it) } }

    val exportReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportSummaryJson(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("pcap_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { openPcapLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).testTag("import_pcap_button")
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import PCAP / PCAPNG")
                }
                if (state.report != null) {
                    OutlinedButton(
                        onClick = { exportReportLauncher.launch("pcap_summary_${System.currentTimeMillis()}.json") },
                        modifier = Modifier.testTag("export_pcap_report_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Report")
                    }
                }
            }
        }

        if (state.isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        state.errorMessage?.let { err ->
            item {
                CyberCard(accentBorder = accents.danger) {
                    Text(err, style = MaterialTheme.typography.bodyMedium, color = accents.danger, modifier = Modifier.padding(14.dp))
                }
            }
        }

        state.statusMessage?.let { msg ->
            item {
                CyberCard(accentBorder = accents.lime) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = accents.lime, modifier = Modifier.padding(12.dp))
                }
            }
        }

        val report = state.report
        if (report == null) {
            item {
                CyberEmptyState(
                    illustrationRes = R.drawable.img_empty_pcap_files,
                    title = "Offline PCAP Inspector",
                    description = "Select a user-supplied .pcap or .pcapng capture from your device via Storage Access Framework. Inspects headers, timestamps, frame counts, and protocol distributions locally without credential extraction.",
                    action = {
                        Button(onClick = { openPcapLauncher.launch(arrayOf("*/*")) }) {
                            Text("Select Capture File")
                        }
                    }
                )
            }
        } else {
            item {
                SectionHeader("Capture Summary", subtitle = report.fileName, accent = accents.cyan)
            }

            item {
                CyberCard(accentBorder = accents.cyan.copy(alpha = 0.5f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(report.formatLabel, accents.cyan)
                            MonoTag("${report.totalFrames} frames", accents.lime)
                            MonoTag("${report.fileSizeBytes} B", accents.blue)
                        }
                        Text("Link Layer: ${report.linkTypeName} (SnapLen ${report.snapLen})", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Frame Size: min ${report.minFrameBytes}B • avg ${"%.1f".format(report.avgFrameBytes)}B • max ${report.maxFrameBytes}B",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            "Window: ${report.firstTimestampIso} → ${report.lastTimestampIso} (${"%.3f".format(report.durationSeconds)}s)",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SectionHeader("Protocol Statistics", accent = accents.teal)
            }

            item {
                CyberCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val total = report.totalFrames.coerceAtLeast(1)
                        report.protocolCounts.forEach { (proto, count) ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(proto, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelMedium)
                                    Text("$count (${(count * 100f / total).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                                }
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / total.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Packet Metadata",
                    subtitle = report.truncatedSampleNote ?: "All ${report.sampledPackets.size} frames",
                    accent = accents.orange
                )
                val protos = listOf("ALL") + report.protocolCounts.keys.take(10)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(protos) { p ->
                        FilterChip(
                            selected = state.protocolFilter == p,
                            onClick = { viewModel.setProtocolFilter(p) },
                            label = { Text(p) }
                        )
                    }
                }
            }

            val packets = report.sampledPackets.filter {
                state.protocolFilter == "ALL" || it.protocol == state.protocolFilter
            }
            items(packets, key = { it.frameNumber }) { pkt ->
                CyberCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MonoTag("#${pkt.frameNumber}", accents.cyan)
                                StatusPill(pkt.protocol, accents.teal)
                            }
                            Text("${pkt.capturedLength}/${pkt.originalLength}B", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("${pkt.source} → ${pkt.destination}", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall)
                        Text(pkt.info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(pkt.timestampIso, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
