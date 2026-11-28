package com.nrsuite.pro.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RuntimeLogEntity::class,
        TrustedNetworkEntity::class,
        BleDeviceHistoryEntity::class,
        IrRemoteEntity::class,
        SshProfileEntity::class,
        SessionHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NrSuiteDatabase : RoomDatabase() {
    abstract fun runtimeLogDao(): RuntimeLogDao
    abstract fun trustedNetworkDao(): TrustedNetworkDao
    abstract fun bleDeviceHistoryDao(): BleDeviceHistoryDao
    abstract fun irRemoteDao(): IrRemoteDao
    abstract fun sshProfileDao(): SshProfileDao
    abstract fun sessionHistoryDao(): SessionHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: NrSuiteDatabase? = null

        fun getInstance(context: Context): NrSuiteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NrSuiteDatabase::class.java,
                    "nrsuite_pro.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
