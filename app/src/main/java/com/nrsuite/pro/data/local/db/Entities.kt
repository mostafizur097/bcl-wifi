package com.nrsuite.pro.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "runtime_logs")
data class RuntimeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // RUNTIME, ERROR, USB, BLE, WIFI, FIRMWARE, SSH, STORAGE
    val level: String,    // INFO, WARN, ERROR, DEBUG
    val message: String,
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "trusted_networks")
data class TrustedNetworkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ssid: String,
    val expectedBssid: String,
    val expectedSecurity: String,
    val vendor: String,
    val notes: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "ble_device_history")
data class BleDeviceHistoryEntity(
    @PrimaryKey val address: String,
    val name: String,
    val lastRssi: Int,
    val manufacturerInfo: String,
    val serviceUuids: String,
    val isTrackerAlert: Boolean,
    val trackerHint: String = "",
    val firstSeen: Long,
    val lastSeen: Long,
    val seenCount: Int
)

@Serializable
@Entity(tableName = "ir_remotes")
data class IrRemoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // TV, Audio, AC, Projector, Custom
    val protocol: String,
    val signalSummary: String,
    val rawSignalsJson: String,
    val sourceFileName: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ssh_profiles")
data class SshProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authType: String, // PASSWORD_PROMPT, ED25519_KEYSTORE, RSA_KEYSTORE
    val encryptedPrivateKeyBase64: String? = null,
    val ivBase64: String? = null,
    val knownHostFingerprint: String? = null,
    val knownHostKeyType: String? = null,
    val lastConnectedAt: Long? = null
)

@Serializable
@Entity(tableName = "session_history")
data class SessionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionType: String, // WIFI_SCAN, BLE_SCAN, USB_SERIAL, SSH, PCAP_INSPECT, FIRMWARE_CHECK
    val targetName: String,
    val status: String,
    val startedAt: Long = System.currentTimeMillis(),
    val details: String = ""
)
