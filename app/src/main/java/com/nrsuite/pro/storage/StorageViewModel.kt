package com.nrsuite.pro.storage

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class ManagedFileItem(
    val name: String,
    val folder: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val sha256Short: String
)

data class UsbMassStorageNode(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productName: String
)

data class StorageUiState(
    val selectedFolder: String = "ALL", // ALL, pcap, firmware, reports, exports, ir
    val files: List<ManagedFileItem> = emptyList(),
    val usbStorageNodes: List<UsbMassStorageNode> = emptyList(),
    val totalWorkspaceBytes: Long = 0L,
    val banner: String? = null
)

class StorageViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val workspaceRoot = File(context.filesDir, "nrsuite_workspace")
    private val folders = listOf("pcap", "firmware", "reports", "exports", "ir")

    private val _uiState = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        folders.forEach { File(workspaceRoot, it).mkdirs() }
        refresh()
    }

    fun selectFolder(folder: String) {
        _uiState.value = _uiState.value.copy(selectedFolder = folder)
        refresh()
    }

    fun dismissBanner() {
        _uiState.value = _uiState.value.copy(banner = null)
    }

    fun refresh() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val targetFolders = if (_uiState.value.selectedFolder == "ALL") folders else listOf(_uiState.value.selectedFolder)
                val items = mutableListOf<ManagedFileItem>()
                var totalBytes = 0L
                for (fName in folders) {
                    val dir = File(workspaceRoot, fName)
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile) totalBytes += f.length()
                    }
                }
                for (fName in targetFolders) {
                    val dir = File(workspaceRoot, fName)
                    dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                        items.add(
                            ManagedFileItem(
                                name = file.name,
                                folder = fName,
                                absolutePath = file.absolutePath,
                                sizeBytes = file.length(),
                                lastModifiedMs = file.lastModified(),
                                sha256Short = computeShortSha256(file)
                            )
                        )
                    }
                }
                items.sortedByDescending { it.lastModifiedMs } to totalBytes
            }

            val usbMass = try {
                usbManager?.deviceList?.values?.filter { dev ->
                    (0 until dev.interfaceCount).any { idx ->
                        dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
                    }
                }?.map { dev ->
                    UsbMassStorageNode(
                        deviceName = dev.deviceName,
                        vendorId = dev.vendorId,
                        productId = dev.productId,
                        productName = dev.productName ?: "USB Mass Storage Drive"
                    )
                }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            _uiState.value = _uiState.value.copy(
                files = loaded.first,
                totalWorkspaceBytes = loaded.second,
                usbStorageNodes = usbMass
            )
        }
    }

    fun importFileToFolder(uri: Uri, targetFolder: String) {
        viewModelScope.launch {
            try {
                val fileName = resolveName(uri).replace(Regex("[^A-Za-z0-9._-]"), "_")
                val destDir = File(workspaceRoot, targetFolder).apply { mkdirs() }
                val destFile = File(destDir, fileName)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Cannot read selected document.")
                }
                container.loggingRepository.log(
                    LogCategory.STORAGE,
                    LogLevel.INFO,
                    "Imported '$fileName' into workspace/$targetFolder (${destFile.length()} B)"
                )
                _uiState.value = _uiState.value.copy(banner = "Imported $fileName to $targetFolder/")
                refresh()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(banner = "Import error: ${e.message}")
            }
        }
    }

    fun exportFileToSaf(item: ManagedFileItem, destUri: Uri) {
        viewModelScope.launch {
            try {
                val src = File(item.absolutePath)
                if (!src.canonicalPath.startsWith(workspaceRoot.canonicalPath + File.separator)) {
                    throw SecurityException("Invalid workspace path.")
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        src.inputStream().use { input -> input.copyTo(out) }
                    } ?: throw IllegalStateException("Cannot write to destination.")
                }
                _uiState.value = _uiState.value.copy(banner = "Exported ${item.name}")
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(banner = "Export error: ${e.message}")
            }
        }
    }

    fun deleteFile(item: ManagedFileItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val f = File(item.absolutePath)
                if (f.canonicalPath.startsWith(workspaceRoot.canonicalPath + File.separator) && f.exists()) {
                    f.delete()
                }
            }
            container.loggingRepository.log(LogCategory.STORAGE, LogLevel.INFO, "Safely deleted workspace file '${item.name}'")
            refresh()
        }
    }

    private fun computeShortSha256(file: File): String {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { s ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = s.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().take(6).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            "--------"
        }
    }

    private fun resolveName(uri: Uri): String {
        var name = "imported_file.bin"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) name = c.getString(idx) ?: name
        }
        return name
    }
}
