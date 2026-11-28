package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.NrSuiteTheme
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.core.work.PeriodicHealthWorker
import com.nrsuite.pro.data.local.prefs.AppSettings
import com.nrsuite.pro.navigation.NrSuiteApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer.get(applicationContext)

        setContent {
            val settings by container.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            LaunchedEffect(settings.autoWorkManagerEnabled) {
                PeriodicHealthWorker.syncSchedule(applicationContext, settings.autoWorkManagerEnabled)
            }

            NrSuiteTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                NrSuiteApp(container = container)
            }
        }
    }
}
