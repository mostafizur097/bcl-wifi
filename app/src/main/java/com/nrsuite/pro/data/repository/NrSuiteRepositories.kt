package com.nrsuite.pro.data.repository

import com.nrsuite.pro.core.security.LogSanitizer
import com.nrsuite.pro.data.local.db.BleDeviceHistoryDao
import com.nrsuite.pro.data.local.db.BleDeviceHistoryEntity
import com.nrsuite.pro.data.local.db.IrRemoteDao
import com.nrsuite.pro.data.local.db.IrRemoteEntity
import com.nrsuite.pro.data.local.db.RuntimeLogDao
import com.nrsuite.pro.data.local.db.RuntimeLogEntity
import com.nrsuite.pro.data.local.db.SessionHistoryDao
import com.nrsuite.pro.data.local.db.SessionHistoryEntity
import com.nrsuite.pro.data.local.db.SshProfileDao
import com.nrsuite.pro.data.local.db.SshProfileEntity
import com.nrsuite.pro.data.local.db.TrustedNetworkDao
import com.nrsuite.pro.data.local.db.TrustedNetworkEntity
import kotlinx.coroutines.flow.Flow

enum class LogCategory {
    RUNTIME, ERROR, USB, BLE, WIFI, FIRMWARE, SSH, STORAGE
}

enum class LogLevel {
    INFO, WARN, ERROR, DEBUG
}

class LoggingRepository(
    private val runtimeLogDao: RuntimeLogDao,
    private val sessionHistoryDao: SessionHistoryDao
) {
    val logs: Flow<List<RuntimeLogEntity>> = runtimeLogDao.observeLogs()
    val recentLogs: Flow<List<RuntimeLogEntity>> = runtimeLogDao.observeRecentLogs(12)
    val sessions: Flow<List<SessionHistoryEntity>> = sessionHistoryDao.observeSessions()

    suspend fun log(
        category: LogCategory,
        level: LogLevel,
        message: String,
        details: String = ""
    ) {
        runtimeLogDao.insertLog(
            RuntimeLogEntity(
                category = category.name,
                level = level.name,
                message = LogSanitizer.redact(message),
                details = LogSanitizer.redact(details)
            )
        )
    }

    suspend fun recordSession(
        sessionType: String,
        targetName: String,
        status: String,
        details: String = ""
    ) {
        sessionHistoryDao.insert(
            SessionHistoryEntity(
                sessionType = sessionType,
                targetName = LogSanitizer.redact(targetName),
                status = status,
                details = LogSanitizer.redact(details)
            )
        )
    }

    suspend fun getAllLogsSnapshot(): List<RuntimeLogEntity> = runtimeLogDao.getAllLogsSnapshot()

    suspend fun pruneOlderThanDays(days: Int) {
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        runtimeLogDao.deleteOlderThan(cutoff)
    }

    suspend fun clearLogs() = runtimeLogDao.clearAll()

    suspend fun clearSessions() = sessionHistoryDao.clearAll()
}

class TrustedNetworkRepository(private val dao: TrustedNetworkDao) {
    val trustedNetworks: Flow<List<TrustedNetworkEntity>> = dao.observeTrustedNetworks()

    suspend fun addOrUpdate(network: TrustedNetworkEntity) = dao.upsert(network)

    suspend fun deleteById(id: Long) = dao.deleteById(id)
}

class BleHistoryRepository(private val dao: BleDeviceHistoryDao) {
    val history: Flow<List<BleDeviceHistoryEntity>> = dao.observeHistory()

    suspend fun recordSighting(
        address: String,
        name: String,
        rssi: Int,
        manufacturerInfo: String,
        serviceUuids: String,
        isTrackerAlert: Boolean,
        trackerHint: String
    ) {
        val now = System.currentTimeMillis()
        val existing = dao.findByAddress(address)
        val updated = if (existing != null) {
            existing.copy(
                name = if (name.isNotBlank() && name != "Unnamed BLE Device") name else existing.name,
                lastRssi = rssi,
                manufacturerInfo = manufacturerInfo.ifBlank { existing.manufacturerInfo },
                serviceUuids = serviceUuids.ifBlank { existing.serviceUuids },
                isTrackerAlert = existing.isTrackerAlert || isTrackerAlert,
                trackerHint = trackerHint.ifBlank { existing.trackerHint },
                lastSeen = now,
                seenCount = existing.seenCount + 1
            )
        } else {
            BleDeviceHistoryEntity(
                address = address,
                name = name,
                lastRssi = rssi,
                manufacturerInfo = manufacturerInfo,
                serviceUuids = serviceUuids,
                isTrackerAlert = isTrackerAlert,
                trackerHint = trackerHint,
                firstSeen = now,
                lastSeen = now,
                seenCount = 1
            )
        }
        dao.upsert(updated)
    }

    suspend fun clearHistory() = dao.clearAll()
}

class IrRemoteRepository(private val dao: IrRemoteDao) {
    val remotes: Flow<List<IrRemoteEntity>> = dao.observeRemotes()

    suspend fun count(): Int = dao.count()

    suspend fun insert(remote: IrRemoteEntity) = dao.insert(remote)

    suspend fun toggleFavorite(id: Long, current: Boolean) = dao.setFavorite(id, !current)

    suspend fun deleteById(id: Long) = dao.deleteById(id)
}

class SshProfileRepository(private val dao: SshProfileDao) {
    val profiles: Flow<List<SshProfileEntity>> = dao.observeProfiles()

    suspend fun save(profile: SshProfileEntity): Long = dao.upsert(profile)

    suspend fun updateKnownHost(id: Long, fingerprint: String, keyType: String) =
        dao.updateKnownHost(id, fingerprint, keyType)

    suspend fun markConnected(id: Long) = dao.updateLastConnected(id, System.currentTimeMillis())

    suspend fun deleteById(id: Long) = dao.deleteById(id)
}
