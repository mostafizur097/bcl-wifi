package com.nrsuite.pro.pcap

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import com.nrsuite.pro.domain.pcap.PcapParser
import com.nrsuite.pro.domain.pcap.PcapSummaryReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class PcapUiState(
    val isLoading: Boolean = false,
    val report: PcapSummaryReport? = null,
    val protocolFilter: String = "ALL",
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class PcapViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val json = Json { prettyPrint = true }

    private val _uiState = MutableStateFlow(PcapUiState())
    val uiState: StateFlow<PcapUiState> = _uiState.asStateFlow()

    fun setProtocolFilter(proto: String) {
        _uiState.value = _uiState.value.copy(protocolFilter = proto)
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, statusMessage = null)
    }

    fun inspectUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, statusMessage = null)
            try {
                val (fileName, fileSize) = queryFileMeta(uri)
                val report = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        PcapParser.parse(stream, fileName, fileSize)
                    } ?: throw IllegalStateException("Cannot open selected PCAP file.")
                }
                // Copy into managed pcap workspace if small enough (<25MB) for workspace tracking
                if (fileSize in 1..(25 * 1024 * 1024)) {
                    withContext(Dispatchers.IO) {
                        val pcapDir = File(context.filesDir, "nrsuite_workspace/pcap").apply { mkdirs() }
                        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(pcapDir, safeName).outputStream().use { out -> input.copyTo(out) }
                        }
                    }
                }
                container.loggingRepository.log(
                    LogCategory.RUNTIME,
                    LogLevel.INFO,
                    "Inspected PCAP '$fileName' (${report.totalFrames} frames, ${report.linkTypeName})"
                )
                container.loggingRepository.recordSession(
                    "PCAP_INSPECT",
                    fileName,
                    "COMPLETED",
                    "${report.totalFrames} frames • ${report.formatLabel}"
                )
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    report = report,
                    protocolFilter = "ALL",
                    statusMessage = "Parsed ${report.totalFrames} frames from $fileName"
                )
            } catch (e: Exception) {
                container.loggingRepository.log(LogCategory.ERROR, LogLevel.ERROR, "PCAP inspection failed: ${e.message}")
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Failed to parse capture file."
                )
            }
        }
    }

    fun exportSummaryJson(uri: Uri) {
        val report = _uiState.value.report ?: return
        viewModelScope.launch {
            try {
                val content = json.encodeToString(report)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(content.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open export destination.")
                }
                _uiState.value = _uiState.value.copy(statusMessage = "Exported PCAP summary JSON report.")
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "Export failed: ${e.message}")
            }
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "capture.pcap"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }
}
