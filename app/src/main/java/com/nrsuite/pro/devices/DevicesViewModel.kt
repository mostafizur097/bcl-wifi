package com.nrsuite.pro.devices

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import com.nrsuite.pro.domain.esp32.NrSuiteEspProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UsbDeviceSummary(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val chipLabel: String,
    val hasPermission: Boolean,
    val isBootloaderMode: Boolean,
    val productName: String,
    val rawDevice: UsbDevice
)

data class SerialLine(
    val timestamp: String,
    val direction: String, // RX, TX, SYS
    val text: String
)

data class DevicesUiState(
    val usbDevices: List<UsbDeviceSummary> = emptyList(),
    val connectedDeviceName: String? = null,
    val connectionState: String = "Disconnected",
    val baudRate: Int = 115200,
    val txBytes: Long = 0,
    val rxBytes: Long = 0,
    val lastHeartbeatAgoSec: Int? = null,
    val espFirmwareVersion: String = "Awaiting HELLO / telemetry",
    val serialLines: List<SerialLine> = emptyList(),
    val hexDisplayMode: Boolean = false,
    val statusBanner: String? = null
)

class DevicesViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val usbDevices = MutableStateFlow<List<UsbDeviceSummary>>(emptyList())
    private val connectedDeviceName = MutableStateFlow<String?>(null)
    private val connectionState = MutableStateFlow("Disconnected")
    private val baudRate = MutableStateFlow(115200)
    private val txBytes = MutableStateFlow(0L)
    private val rxBytes = MutableStateFlow(0L)
    private val lastHeartbeatMs = MutableStateFlow<Long?>(null)
    private val espFirmwareVersion = MutableStateFlow("Awaiting HELLO / telemetry")
    private val serialLines = MutableStateFlow<List<SerialLine>>(emptyList())
    private val hexDisplayMode = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)

    private var transceiver: UsbSerialTransceiver? = null
    private var heartbeatJob: Job? = null
    private var sequenceCounter = 1

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    refreshUsbDevices()
                    if (granted) {
                        @Suppress("DEPRECATION")
                        val dev = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                        dev?.let { connectUsbDevice(it) }
                    } else {
                        statusBanner.value = "USB Host permission denied by user."
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    refreshUsbDevices()
                    appendLine("SYS", "USB device attached.")
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    disconnectUsb(attemptRecovery = true)
                    refreshUsbDevices()
                }
            }
        }
    }

    val uiState: StateFlow<DevicesUiState> = combine(
        usbDevices,
        connectedDeviceName,
        connectionState,
        baudRate,
        txBytes,
        rxBytes,
        lastHeartbeatMs,
        espFirmwareVersion,
        serialLines,
        hexDisplayMode,
        statusBanner
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val devs = values[0] as List<UsbDeviceSummary>
        val connName = values[1] as String?
        val connState = values[2] as String
        val baud = values[3] as Int
        val tx = values[4] as Long
        val rx = values[5] as Long
        val hbMs = values[6] as Long?
        val fw = values[7] as String
        @Suppress("UNCHECKED_CAST")
        val lines = values[8] as List<SerialLine>
        val hexMode = values[9] as Boolean
        val banner = values[10] as String?

        val hbAgo = hbMs?.let { ((System.currentTimeMillis() - it) / 1000L).toInt().coerceAtLeast(0) }
        DevicesUiState(
            usbDevices = devs,
            connectedDeviceName = connName,
            connectionState = connState,
            baudRate = baud,
            txBytes = tx,
            rxBytes = rx,
            lastHeartbeatAgoSec = hbAgo,
            espFirmwareVersion = fw,
            serialLines = lines,
            hexDisplayMode = hexMode,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DevicesUiState()
    )

    init {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(usbReceiver, filter)
        }
        refreshUsbDevices()
    }

    fun refreshUsbDevices() {
        val mgr = usbManager ?: return
        val list = mgr.deviceList.values.map { dev ->
            UsbDeviceSummary(
                deviceName = dev.deviceName,
                vendorId = dev.vendorId,
                productId = dev.productId,
                chipLabel = NrSuiteEspProtocol.identifyUsbChip(dev.vendorId, dev.productId),
                hasPermission = mgr.hasPermission(dev),
                isBootloaderMode = NrSuiteEspProtocol.isBootloaderPid(dev.vendorId, dev.productId),
                productName = dev.productName ?: "USB Serial Node",
                rawDevice = dev
            )
        }
        usbDevices.value = list
    }

    fun requestPermissionAndConnect(summary: UsbDeviceSummary) {
        val mgr = usbManager ?: return
        if (mgr.hasPermission(summary.rawDevice)) {
            connectUsbDevice(summary.rawDevice)
        } else {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION).setPackage(context.packageName), flags)
            mgr.requestPermission(summary.rawDevice, pi)
        }
    }

    fun setBaudRate(rate: Int) {
        baudRate.value = rate
    }

    fun toggleHexDisplay() {
        hexDisplayMode.value = !hexDisplayMode.value
    }

    fun dismissBanner() {
        statusBanner.value = null
    }

    fun clearMonitor() {
        serialLines.value = emptyList()
        txBytes.value = 0L
        rxBytes.value = 0L
    }

    private fun connectUsbDevice(device: UsbDevice) {
        val mgr = usbManager ?: return
        disconnectUsb(attemptRecovery = false)
        val t = UsbSerialTransceiver(mgr, device, baudRate.value)
        val opened = t.open(
            scope = viewModelScope,
            onBytesReceived = { bytes ->
                rxBytes.value += bytes.size
                handleIncomingBytes(bytes)
            },
            onError = { err ->
                viewModelScope.launch {
                    container.loggingRepository.log(LogCategory.USB, LogLevel.ERROR, err)
                }
                appendLine("SYS", err)
                disconnectUsb(attemptRecovery = true)
            }
        )
        if (opened) {
            transceiver = t
            connectedDeviceName.value = "${NrSuiteEspProtocol.identifyUsbChip(device.vendorId, device.productId)} (${device.deviceName})"
            connectionState.value = "Connected (${baudRate.value} baud)"
            appendLine("SYS", "Opened USB Serial @ ${baudRate.value} 8N1")
            sendProtocolFrame(NrSuiteEspProtocol.FrameType.HELLO, "NRSUITE-1.3".toByteArray())
            startHeartbeatLoop()
            viewModelScope.launch {
                container.loggingRepository.log(LogCategory.USB, LogLevel.INFO, "Connected ESP32 USB serial: ${device.deviceName}")
                container.loggingRepository.recordSession("USB_SERIAL", NrSuiteEspProtocol.identifyUsbChip(device.vendorId, device.productId), "CONNECTED")
            }
        }
    }

    private fun handleIncomingBytes(bytes: ByteArray) {
        val frame = NrSuiteEspProtocol.decodeFrame(bytes)
        if (frame != null) {
            lastHeartbeatMs.value = System.currentTimeMillis()
            val payloadStr = String(frame.payload, Charsets.UTF_8).filter { it in ' '..'~' }
            if (frame.type == NrSuiteEspProtocol.FrameType.HELLO || frame.type == NrSuiteEspProtocol.FrameType.TELEMETRY) {
                if (payloadStr.isNotBlank()) espFirmwareVersion.value = payloadStr
            }
            appendLine("RX", "[FRAME ${frame.type.name} #${frame.sequence}] $payloadStr")
        } else {
            val formatted = if (hexDisplayMode.value) {
                bytes.joinToString(" ") { "%02X".format(it) }
            } else {
                String(bytes, Charsets.UTF_8).replace("\r", "").trimEnd('\n')
            }
            if (formatted.isNotBlank()) appendLine("RX", formatted)
        }
    }

    fun sendTextCommand(command: String) {
        if (command.isBlank()) return
        val bytes = (command.trimEnd() + "\r\n").toByteArray(Charsets.UTF_8)
        sendRawBytes(bytes, command)
    }

    fun sendProtocolFrame(type: NrSuiteEspProtocol.FrameType, payload: ByteArray = ByteArray(0)) {
        val seq = sequenceCounter++
        val frame = NrSuiteEspProtocol.encodeFrame(type, seq, payload)
        sendRawBytes(frame, "[PROTO ${type.name} #$seq]")
    }

    private fun sendRawBytes(bytes: ByteArray, label: String) {
        val t = transceiver ?: run {
            statusBanner.value = "Connect a USB ESP32 device first."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val written = t.write(bytes)
            if (written > 0) {
                txBytes.value += written
                appendLine("TX", label)
            } else {
                appendLine("SYS", "TX write returned $written")
            }
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            val intervalSec = container.settingsDataStore.settingsFlow.first().esp32HeartbeatIntervalSec
            while (isActive && transceiver != null) {
                delay(intervalSec * 1000L)
                if (transceiver != null) {
                    sendProtocolFrame(NrSuiteEspProtocol.FrameType.HEARTBEAT)
                }
            }
        }
    }

    fun disconnectUsb(attemptRecovery: Boolean = false) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        transceiver?.close()
        transceiver = null
        connectedDeviceName.value = null
        connectionState.value = if (attemptRecovery) "Disconnected — Waiting for USB re-attach" else "Disconnected"
    }

    private fun appendLine(dir: String, text: String) {
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val updated = (serialLines.value + SerialLine(ts, dir, text)).takeLast(250)
        serialLines.value = updated
    }

    override fun onCleared() {
        super.onCleared()
        disconnectUsb(false)
        try { context.unregisterReceiver(usbReceiver) } catch (_: Exception) {}
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.nrsuite.pro.USB_PERMISSION"
    }
}
