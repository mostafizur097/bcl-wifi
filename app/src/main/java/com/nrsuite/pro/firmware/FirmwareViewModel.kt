package com.nrsuite.pro.firmware

import android.content.Context
import android.hardware.usb.UsbManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import com.nrsuite.pro.domain.esp32.NrSuiteEspProtocol
import com.nrsuite.pro.domain.firmware.EspTargetChip
import com.nrsuite.pro.domain.firmware.FirmwareInspectionResult
import com.nrsuite.pro.domain.firmware.FirmwareInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BootloaderUsbStatus(
    val detected: Boolean = false,
    val deviceSummary: String = "No USB bootloader device detected"
)

data class FirmwareUiState(
    val selectedTarget: EspTargetChip = EspTargetChip.ESP32_S3,
    val isInspecting: Boolean = false,
    val inspection: FirmwareInspectionResult? = null,
    val bootloaderStatus: BootloaderUsbStatus = BootloaderUsbStatus(),
    val userConfirmedFlashGate: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class FirmwareViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _uiState = MutableStateFlow(FirmwareUiState())
    val uiState: StateFlow<FirmwareUiState> = _uiState.asStateFlow()

    private var lastUri: Uri? = null

    init {
        checkUsbBootloader()
    }

    fun selectTargetChip(chip: EspTargetChip) {
        _uiState.value = _uiState.value.copy(selectedTarget = chip, userConfirmedFlashGate = false)
        lastUri?.let { inspectFirmwareUri(it) }
    }

    fun setFlashConfirmed(confirmed: Boolean) {
        _uiState.value = _uiState.value.copy(userConfirmedFlashGate = confirmed)
    }

    fun checkUsbBootloader() {
        val devices = try { usbManager?.deviceList?.values?.toList().orEmpty() } catch (_: Exception) { emptyList() }
        val target = _uiState.value.selectedTarget
        val match = devices.find { dev ->
            NrSuiteEspProtocol.isBootloaderPid(dev.vendorId, dev.productId) ||
                dev.productId in target.romBootloaderUsbPids
        }
        val status = if (match != null) {
            BootloaderUsbStatus(
                detected = true,
                deviceSummary = "${NrSuiteEspProtocol.identifyUsbChip(match.vendorId, match.productId)} (VID 0x%04X PID 0x%04X)".format(
                    match.vendorId,
                    match.productId
                )
            )
        } else {
            BootloaderUsbStatus(
                detected = false,
                deviceSummary = "No ESP32 USB bootloader / UART bridge attached. Hold BOOT (GPIO0) + tap RESET."
            )
        }
        _uiState.value = _uiState.value.copy(bootloaderStatus = status)
    }

    fun inspectFirmwareUri(uri: Uri) {
        lastUri = uri
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInspecting = true, errorMessage = null, statusMessage = null, userConfirmedFlashGate = false)
            try {
                val (name, size) = queryFileMeta(uri)
                val target = _uiState.value.selectedTarget
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        FirmwareInspector.inspect(stream, name, size, target)
                    } ?: throw IllegalStateException("Cannot open selected firmware file.")
                }
                container.loggingRepository.log(
                    LogCategory.FIRMWARE,
                    if (result.isValidFormat && result.isCompatibleWithSelectedTarget) LogLevel.INFO else LogLevel.WARN,
                    "Validated firmware '${result.fileName}' (${result.format}) SHA-256: ${result.sha256Hex.take(16)}..."
                )
                container.loggingRepository.recordSession(
                    "FIRMWARE_CHECK",
                    result.fileName,
                    if (result.isCompatibleWithSelectedTarget) "VALIDATED" else "MISMATCH",
                    result.compatibilityNotes
                )
                _uiState.value = _uiState.value.copy(
                    isInspecting = false,
                    inspection = result,
                    statusMessage = "SHA-256 & header validation complete."
                )
            } catch (e: Exception) {
                container.loggingRepository.log(LogCategory.FIRMWARE, LogLevel.ERROR, "Firmware validation error: ${e.message}")
                _uiState.value = _uiState.value.copy(
                    isInspecting = false,
                    errorMessage = e.message ?: "Failed to inspect firmware."
                )
            }
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "firmware.bin"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
            if (c.moveToFirst()) {
                if (nIdx >= 0) name = c.getString(nIdx) ?: name
                if (sIdx >= 0) size = c.getLong(sIdx)
            }
        }
        return name to size
    }
}
