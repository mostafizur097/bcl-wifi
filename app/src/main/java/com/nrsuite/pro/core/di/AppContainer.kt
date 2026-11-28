package com.nrsuite.pro.core.di

import android.content.Context
import android.os.SystemClock
import com.nrsuite.pro.data.local.db.NrSuiteDatabase
import com.nrsuite.pro.data.local.prefs.SettingsDataStore
import com.nrsuite.pro.data.repository.BleHistoryRepository
import com.nrsuite.pro.data.repository.IrRemoteRepository
import com.nrsuite.pro.data.repository.LoggingRepository
import com.nrsuite.pro.data.repository.SshProfileRepository
import com.nrsuite.pro.data.repository.TrustedNetworkRepository

class AppContainer private constructor(context: Context) {
    val appContext: Context = context.applicationContext
    val appStartElapsedMs: Long = SystemClock.elapsedRealtime()

    val database: NrSuiteDatabase = NrSuiteDatabase.getInstance(appContext)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)

    val loggingRepository = LoggingRepository(
        database.runtimeLogDao(),
        database.sessionHistoryDao()
    )
    val trustedNetworkRepository = TrustedNetworkRepository(database.trustedNetworkDao())
    val bleHistoryRepository = BleHistoryRepository(database.bleDeviceHistoryDao())
    val irRemoteRepository = IrRemoteRepository(database.irRemoteDao())
    val sshProfileRepository = SshProfileRepository(database.sshProfileDao())

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun get(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context).also { INSTANCE = it }
            }
        }
    }
}
