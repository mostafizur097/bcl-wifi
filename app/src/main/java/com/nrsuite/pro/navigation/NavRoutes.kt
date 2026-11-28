package com.nrsuite.pro.navigation

import kotlinx.serialization.Serializable

sealed interface NrRoute {
    @Serializable data object Home : NrRoute
    @Serializable data object Wifi : NrRoute
    @Serializable data object Ble : NrRoute
    @Serializable data object Devices : NrRoute
    @Serializable data object Tools : NrRoute
    @Serializable data object Terminal : NrRoute
    @Serializable data object Logs : NrRoute
    @Serializable data object Roadmap : NrRoute
    @Serializable data object Settings : NrRoute

    // Sub-destinations
    @Serializable data object WiFiScanner : NrRoute
    @Serializable data object PcapInspector : NrRoute
    @Serializable data object IrLibrary : NrRoute
    @Serializable data object FirmwareManager : NrRoute
    @Serializable data object Sensors : NrRoute
    @Serializable data object StorageBrowser : NrRoute
}
