package com.nrsuite.pro.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.oui.OuiLookup
import com.nrsuite.pro.core.permissions.PermissionHelper
import com.nrsuite.pro.data.local.db.BleDeviceHistoryEntity
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class BleScanItem(
    val address: String,
    val name: String,
    val rssi: Int,
    val isConnectable: Boolean,
    val vendor: String,
    val manufacturerInfo: String,
    val serviceUuids: List<String>,
    val trackerAlert: String?,
    val rawDevice: BluetoothDevice
)

data class GattCharacteristicInfo(
    val uuid: String,
    val propertiesLabel: String,
    val readable: Boolean,
    val valueHex: String? = null,
    val valueUtf8: String? = null
)

data class GattServiceInfo(
    val uuid: String,
    val name: String,
    val characteristics: List<GattCharacteristicInfo>
)

data class BleUiState(
    val hasPermissions: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val devices: List<BleScanItem> = emptyList(),
    val history: List<BleDeviceHistoryEntity> = emptyList(),
    val gattStatus: String = "Disconnected",
    val connectedAddress: String? = null,
    val gattServices: List<GattServiceInfo> = emptyList(),
    val banner: String? = null
)

class BleViewModel(private val container: AppContainer) : ViewModel() {
    private val context = container.appContext
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val discoveredMap = linkedMapOf<String, BleScanItem>()
    private val scannedList = MutableStateFlow<List<BleScanItem>>(emptyList())
    private val isScanning = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val gattStatus = MutableStateFlow("Disconnected")
    private val connectedAddress = MutableStateFlow<String?>(null)
    private val gattServices = MutableStateFlow<List<GattServiceInfo>>(emptyList())
    private val banner = MutableStateFlow<String?>(null)
    private val permRefresh = MutableStateFlow(0)

    private var activeGatt: BluetoothGatt? = null

    val uiState: StateFlow<BleUiState> = combine(
        scannedList,
        container.bleHistoryRepository.history,
        isScanning,
        searchQuery,
        gattStatus,
        connectedAddress,
        gattServices,
        banner,
        permRefresh
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val raw = values[0] as List<BleScanItem>
        @Suppress("UNCHECKED_CAST")
        val hist = values[1] as List<BleDeviceHistoryEntity>
        val scanning = values[2] as Boolean
        val q = values[3] as String
        val status = values[4] as String
        val connAddr = values[5] as String?
        @Suppress("UNCHECKED_CAST")
        val services = values[6] as List<GattServiceInfo>
        val msg = values[7] as String?

        val filtered = raw.filter {
            q.isBlank() ||
                it.name.contains(q, ignoreCase = true) ||
                it.address.contains(q, ignoreCase = true) ||
                it.vendor.contains(q, ignoreCase = true) ||
                it.manufacturerInfo.contains(q, ignoreCase = true)
        }.sortedByDescending { it.rssi }

        BleUiState(
            hasPermissions = PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredBlePermissions()),
            bluetoothEnabled = bluetoothAdapter?.isEnabled == true,
            isScanning = scanning,
            searchQuery = q,
            devices = filtered,
            history = hist,
            gattStatus = status,
            connectedAddress = connAddr,
            gattServices = services,
            banner = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BleUiState()
    )

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = try {
                result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE Device"
            } catch (_: SecurityException) {
                "Unnamed BLE Device"
            }
            val record = result.scanRecord
            val mfgBuilder = StringBuilder()
            var trackerHint: String? = null

            val mfgData = record?.manufacturerSpecificData
            if (mfgData != null && mfgData.size() > 0) {
                for (i in 0 until mfgData.size()) {
                    val mfgId = mfgData.keyAt(i)
                    val bytes = mfgData.valueAt(i)
                    val hex = bytes.take(12).joinToString(" ") { "%02X".format(it) }
                    mfgBuilder.append("ID 0x%04X: %s".format(mfgId, hex))
                    if (mfgId == 0x004C && bytes.isNotEmpty() && (bytes[0].toInt() and 0xFF) == 0x12) {
                        trackerHint = "Apple FindMy / AirTag-compatible beacon signature"
                    }
                }
            }

            val uuids = record?.serviceUuids?.map { it.uuid.toString().uppercase() }.orEmpty()
            for (u in uuids) {
                when {
                    u.startsWith("0000FD6F") -> trackerHint = "Exposure / Proximity Beacon (0xFD6F)"
                    u.startsWith("0000FEED") -> trackerHint = "Tile Tracker Advertisement (0xFEED)"
                    u.startsWith("0000FD5A") -> trackerHint = "Samsung SmartTag Advertisement (0xFD5A)"
                    u.startsWith("0000FE2C") -> trackerHint = "Google Fast Pair / Find Hub (0xFE2C)"
                }
            }

            val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else true
            val item = BleScanItem(
                address = address,
                name = name,
                rssi = result.rssi,
                isConnectable = connectable,
                vendor = OuiLookup.lookupVendor(address),
                manufacturerInfo = mfgBuilder.toString().ifBlank { "None advertised" },
                serviceUuids = uuids,
                trackerAlert = trackerHint,
                rawDevice = device
            )
            discoveredMap[address] = item
            scannedList.value = discoveredMap.values.toList()

            viewModelScope.launch {
                container.bleHistoryRepository.recordSighting(
                    address = address,
                    name = name,
                    rssi = result.rssi,
                    manufacturerInfo = item.manufacturerInfo,
                    serviceUuids = uuids.joinToString(","),
                    isTrackerAlert = trackerHint != null,
                    trackerHint = trackerHint.orEmpty()
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning.value = false
            banner.value = "BLE scan failed with OS code $errorCode."
        }
    }

    fun onPermissionsChanged() { permRefresh.value++ }
    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun dismissBanner() { banner.value = null }

    @SuppressLint("MissingPermission")
    fun toggleScan() {
        permRefresh.value++
        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredBlePermissions())) {
            banner.value = "Grant Bluetooth Scan & Connect permissions first."
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            banner.value = "Bluetooth is turned off or unsupported on this device."
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            banner.value = "BluetoothLeScanner unavailable."
            return
        }
        if (isScanning.value) {
            scanner.stopScan(scanCallback)
            isScanning.value = false
            viewModelScope.launch {
                container.loggingRepository.log(LogCategory.BLE, LogLevel.INFO, "BLE scan stopped (${discoveredMap.size} devices)")
            }
        } else {
            discoveredMap.clear()
            scannedList.value = emptyList()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, scanCallback)
            isScanning.value = true
            viewModelScope.launch {
                container.loggingRepository.log(LogCategory.BLE, LogLevel.INFO, "BLE passive scan started")
                container.loggingRepository.recordSession("BLE_SCAN", "LE Advertisement Scanner", "ACTIVE")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectAndDiscoverGatt(item: BleScanItem) {
        if (!PermissionHelper.hasAllPermissions(context, PermissionHelper.requiredBlePermissions())) return
        disconnectGatt()
        gattStatus.value = "Connecting to ${item.address}..."
        connectedAddress.value = item.address
        gattServices.value = emptyList()

        activeGatt = item.rawDevice.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        gattStatus.value = "Connected — Discovering GATT services..."
                        gatt.discoverServices()
                        viewModelScope.launch {
                            container.loggingRepository.log(LogCategory.BLE, LogLevel.INFO, "GATT connected to ${item.address}")
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        gattStatus.value = "Disconnected (status=$status)"
                        connectedAddress.value = null
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    gattStatus.value = "GATT Ready (${gatt.services.size} services)"
                    gattServices.value = gatt.services.map { svc ->
                        GattServiceInfo(
                            uuid = svc.uuid.toString().uppercase(),
                            name = lookupGattServiceName(svc.uuid),
                            characteristics = svc.characteristics.map { ch ->
                                val props = ch.properties
                                val propLabels = buildList {
                                    if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) add("READ")
                                    if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) add("WRITE")
                                    if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) add("NOTIFY")
                                    if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) add("INDICATE")
                                }
                                GattCharacteristicInfo(
                                    uuid = ch.uuid.toString().uppercase(),
                                    propertiesLabel = propLabels.joinToString(" | ").ifBlank { "NONE" },
                                    readable = (props and BluetoothGattCharacteristic.PROPERTY_READ) != 0
                                )
                            }
                        )
                    }
                } else {
                    gattStatus.value = "Service discovery failed ($status)"
                }
            }

            @Deprecated("Used for minSdk 24+ compatibility")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    val bytes = characteristic.value ?: ByteArray(0)
                    updateCharacteristicValue(characteristic.uuid.toString().uppercase(), bytes)
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    updateCharacteristicValue(characteristic.uuid.toString().uppercase(), value)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun readCharacteristic(serviceUuid: String, charUuid: String) {
        val gatt = activeGatt ?: return
        val svc = gatt.getService(UUID.fromString(serviceUuid)) ?: return
        val ch = svc.getCharacteristic(UUID.fromString(charUuid)) ?: return
        gatt.readCharacteristic(ch)
    }

    private fun updateCharacteristicValue(charUuid: String, bytes: ByteArray) {
        val hex = bytes.joinToString(" ") { "%02X".format(it) }
        val utf8 = String(bytes, Charsets.UTF_8).filter { it in ' '..'~' }
        gattServices.value = gattServices.value.map { svc ->
            svc.copy(
                characteristics = svc.characteristics.map { ch ->
                    if (ch.uuid == charUuid) ch.copy(valueHex = hex, valueUtf8 = utf8.ifBlank { null }) else ch
                }
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectGatt() {
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (_: Exception) {
        }
        activeGatt = null
        connectedAddress.value = null
        gattStatus.value = "Disconnected"
        gattServices.value = emptyList()
    }

    fun clearHistory() {
        viewModelScope.launch { container.bleHistoryRepository.clearHistory() }
    }

    private fun lookupGattServiceName(uuid: UUID): String {
        val short = uuid.toString().uppercase().substring(4, 8)
        return when {
            uuid.toString().equals("6E400001-B5A3-F393-E0A9-E50E24DCCA9E", ignoreCase = true) -> "Nordic UART Service (ESP32 BLE)"
            short == "1800" -> "Generic Access"
            short == "1801" -> "Generic Attribute"
            short == "180A" -> "Device Information"
            short == "180F" -> "Battery Service"
            short == "180D" -> "Heart Rate"
            short == "1812" -> "HID over GATT"
            else -> "GATT Service (0x$short)"
        }
    }

    @SuppressLint("MissingPermission")
    override fun onCleared() {
        super.onCleared()
        try {
            if (isScanning.value) bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {}
        disconnectGatt()
    }
}
