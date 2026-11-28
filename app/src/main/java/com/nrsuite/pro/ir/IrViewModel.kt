package com.nrsuite.pro.ir

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.local.db.IrRemoteEntity
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import com.nrsuite.pro.domain.ir.FlipperIrParser
import com.nrsuite.pro.domain.ir.IrSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class IrUiState(
    val hasPhoneIrBlaster: Boolean = false,
    val hasEsp32UsbAttached: Boolean = false,
    val carrierRangesLabel: String = "No built-in IR blaster detected",
    val searchQuery: String = "",
    val selectedCategory: String = "ALL",
    val remotes: List<IrRemoteEntity> = emptyList(),
    val pendingTransmitRequest: Pair<IrRemoteEntity, IrSignal>? = null,
    val statusBanner: String? = null
)

class IrViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val json = Json

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("ALL")
    private val pendingTransmit = MutableStateFlow<Pair<IrRemoteEntity, IrSignal>?>(null)
    private val statusBanner = MutableStateFlow<String?>(null)

    val uiState: StateFlow<IrUiState> = combine(
        container.irRemoteRepository.remotes,
        searchQuery,
        selectedCategory,
        pendingTransmit,
        statusBanner
    ) { remotes, query, category, pending, banner ->
        val hasIr = try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR) &&
                irManager?.hasIrEmitter() == true
        } catch (_: Exception) {
            false
        }
        val carrierRanges = if (hasIr) {
            try {
                irManager?.carrierFrequencies?.joinToString(", ") { "${it.minFrequency / 1000}-${it.maxFrequency / 1000}kHz" }
                    ?: "38kHz supported"
            } catch (_: Exception) {
                "Built-in IR ready"
            }
        } else {
            "No phone IR emitter — requires ESP32 IR transceiver"
        }

        val hasEspUsb = try {
            usbManager?.deviceList?.values?.any {
                it.vendorId in setOf(0x303A, 0x10C4, 0x1A86, 0x0403)
            } == true
        } catch (_: Exception) {
            false
        }

        val filtered = remotes.filter { remote ->
            val catOk = when (category) {
                "ALL" -> true
                "FAVORITES" -> remote.isFavorite
                else -> remote.category.equals(category, ignoreCase = true)
            }
            val qOk = query.isBlank() ||
                remote.name.contains(query, ignoreCase = true) ||
                remote.protocol.contains(query, ignoreCase = true) ||
                remote.signalSummary.contains(query, ignoreCase = true)
            catOk && qOk
        }

        IrUiState(
            hasPhoneIrBlaster = hasIr,
            hasEsp32UsbAttached = hasEspUsb,
            carrierRangesLabel = carrierRanges,
            searchQuery = query,
            selectedCategory = category,
            remotes = filtered,
            pendingTransmitRequest = pending,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = IrUiState()
    )

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setCategory(c: String) { selectedCategory.value = c }
    fun dismissBanner() { statusBanner.value = null }

    fun importFlipperIr(uri: Uri, category: String = "Custom") {
        viewModelScope.launch {
            try {
                val fileName = resolveFileName(uri)
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read selected .ir file.")
                }
                val parsed = FlipperIrParser.parse(text)
                val remoteName = fileName.substringBeforeLast('.')
                val protocols = parsed.signals.map { it.protocol }.distinct().joinToString(", ")
                val summary = "${parsed.signals.size} signal(s): ${parsed.signals.take(4).joinToString { it.name }}"
                val signalsJson = json.encodeToString(parsed.signals)

                container.irRemoteRepository.insert(
                    IrRemoteEntity(
                        name = remoteName,
                        category = category,
                        protocol = protocols,
                        signalSummary = summary,
                        rawSignalsJson = signalsJson,
                        sourceFileName = fileName
                    )
                )
                container.loggingRepository.log(
                    LogCategory.RUNTIME,
                    LogLevel.INFO,
                    "Imported Flipper .ir library '$fileName' (${parsed.signals.size} signals)"
                )
                statusBanner.value = "Imported '$remoteName' with ${parsed.signals.size} IR signal(s)."
            } catch (e: Exception) {
                statusBanner.value = "Import failed: ${e.message}"
            }
        }
    }

    fun decodeSignals(remote: IrRemoteEntity): List<IrSignal> {
        return try {
            json.decodeFromString<List<IrSignal>>(remote.rawSignalsJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleFavorite(remote: IrRemoteEntity) {
        viewModelScope.launch {
            container.irRemoteRepository.toggleFavorite(remote.id, remote.isFavorite)
        }
    }

    fun deleteRemote(id: Long) {
        viewModelScope.launch {
            container.irRemoteRepository.deleteById(id)
        }
    }

    fun requestTransmitAuthorization(remote: IrRemoteEntity, signal: IrSignal) {
        pendingTransmit.value = remote to signal
    }

    fun cancelTransmit() {
        pendingTransmit.value = null
    }

    fun confirmAuthorizedTransmit() {
        val req = pendingTransmit.value ?: return
        pendingTransmit.value = null
        val (remote, signal) = req

        if (!uiState.value.hasPhoneIrBlaster) {
            statusBanner.value = "Built-in phone IR emitter unavailable. Connect an authorized ESP32 IR transceiver node in Devices."
            return
        }
        val patternPair = FlipperIrParser.toTransmitPattern(signal)
        if (patternPair == null) {
            statusBanner.value = "Protocol '${signal.protocol}' requires raw timing data or ESP32 IR modulator."
            return
        }
        try {
            irManager?.transmit(patternPair.first, patternPair.second)
            viewModelScope.launch {
                container.loggingRepository.log(
                    LogCategory.RUNTIME,
                    LogLevel.INFO,
                    "Authorized IR transmit: ${remote.name} -> ${signal.name} (${patternPair.first} Hz)"
                )
            }
            statusBanner.value = "Transmitted '${signal.name}' via ConsumerIrManager (${patternPair.first} Hz)."
        } catch (e: Exception) {
            statusBanner.value = "IR transmit error: ${e.message}"
        }
    }

    private fun resolveFileName(uri: Uri): String {
        var name = "remote.ir"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) name = c.getString(idx) ?: name
        }
        return name
    }
}
