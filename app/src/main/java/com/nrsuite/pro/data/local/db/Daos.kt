package com.nrsuite.pro.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuntimeLogDao {
    @Query("SELECT * FROM runtime_logs ORDER BY timestamp DESC LIMIT 1000")
    fun observeLogs(): Flow<List<RuntimeLogEntity>>

    @Query("SELECT * FROM runtime_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int): Flow<List<RuntimeLogEntity>>

    @Query("SELECT * FROM runtime_logs ORDER BY timestamp DESC")
    suspend fun getAllLogsSnapshot(): List<RuntimeLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: RuntimeLogEntity)

    @Query("DELETE FROM runtime_logs WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long)

    @Query("DELETE FROM runtime_logs")
    suspend fun clearAll()
}

@Dao
interface TrustedNetworkDao {
    @Query("SELECT * FROM trusted_networks ORDER BY ssid ASC")
    fun observeTrustedNetworks(): Flow<List<TrustedNetworkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(network: TrustedNetworkEntity)

    @Query("DELETE FROM trusted_networks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BleDeviceHistoryDao {
    @Query("SELECT * FROM ble_device_history ORDER BY lastSeen DESC")
    fun observeHistory(): Flow<List<BleDeviceHistoryEntity>>

    @Query("SELECT * FROM ble_device_history WHERE address = :address LIMIT 1")
    suspend fun findByAddress(address: String): BleDeviceHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: BleDeviceHistoryEntity)

    @Query("DELETE FROM ble_device_history")
    suspend fun clearAll()
}

@Dao
interface IrRemoteDao {
    @Query("SELECT * FROM ir_remotes ORDER BY isFavorite DESC, createdAt DESC")
    fun observeRemotes(): Flow<List<IrRemoteEntity>>

    @Query("SELECT COUNT(*) FROM ir_remotes")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(remote: IrRemoteEntity)

    @Query("UPDATE ir_remotes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM ir_remotes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SshProfileDao {
    @Query("SELECT * FROM ssh_profiles ORDER BY id DESC")
    fun observeProfiles(): Flow<List<SshProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: SshProfileEntity): Long

    @Update
    suspend fun update(profile: SshProfileEntity)

    @Query("UPDATE ssh_profiles SET knownHostFingerprint = :fingerprint, knownHostKeyType = :keyType WHERE id = :id")
    suspend fun updateKnownHost(id: Long, fingerprint: String, keyType: String)

    @Query("UPDATE ssh_profiles SET lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun updateLastConnected(id: Long, timestamp: Long)

    @Query("DELETE FROM ssh_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SessionHistoryDao {
    @Query("SELECT * FROM session_history ORDER BY startedAt DESC LIMIT 200")
    fun observeSessions(): Flow<List<SessionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionHistoryEntity)

    @Query("DELETE FROM session_history")
    suspend fun clearAll()
}
