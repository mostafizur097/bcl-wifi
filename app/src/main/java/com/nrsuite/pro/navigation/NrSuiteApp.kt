package com.nrsuite.pro.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.ble.BleScreen
import com.nrsuite.pro.ble.BleViewModel
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.dashboard.DashboardScreen
import com.nrsuite.pro.dashboard.DashboardViewModel
import com.nrsuite.pro.devices.DevicesScreen
import com.nrsuite.pro.devices.DevicesViewModel
import com.nrsuite.pro.firmware.FirmwareScreen
import com.nrsuite.pro.firmware.FirmwareViewModel
import com.nrsuite.pro.ir.IrScreen
import com.nrsuite.pro.ir.IrViewModel
import com.nrsuite.pro.logs.LogsScreen
import com.nrsuite.pro.logs.LogsViewModel
import com.nrsuite.pro.pcap.PcapScreen
import com.nrsuite.pro.pcap.PcapViewModel
import com.nrsuite.pro.roadmap.RoadmapScreen
import com.nrsuite.pro.sensors.SensorsScreen
import com.nrsuite.pro.sensors.SensorsViewModel
import com.nrsuite.pro.settings.SettingsScreen
import com.nrsuite.pro.settings.SettingsViewModel
import com.nrsuite.pro.storage.StorageScreen
import com.nrsuite.pro.storage.StorageViewModel
import com.nrsuite.pro.terminal.TerminalScreen
import com.nrsuite.pro.terminal.TerminalViewModel
import com.nrsuite.pro.tools.ToolsHubScreen
import com.nrsuite.pro.wifi.WifiScreen
import com.nrsuite.pro.wifi.WifiViewModel
import com.nrsuite.pro.wifiscanner.WiFiScannerScreen
import com.nrsuite.pro.wifiscanner.WiFiScannerViewModel
import kotlinx.coroutines.launch

private data class NavDestinationSpec(
    val route: NrRoute,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val AllNineDestinations = listOf(
    NavDestinationSpec(NrRoute.Home, "Home", Icons.Filled.Dashboard, "nav_home"),
    NavDestinationSpec(NrRoute.Wifi, "WiFi", Icons.Filled.Wifi, "nav_wifi"),
    NavDestinationSpec(NrRoute.Ble, "BLE", Icons.Filled.Bluetooth, "nav_ble"),
    NavDestinationSpec(NrRoute.Devices, "Devices", Icons.Filled.DeveloperBoard, "nav_devices"),
    NavDestinationSpec(NrRoute.Tools, "Tools", Icons.Filled.Build, "nav_tools"),
    NavDestinationSpec(NrRoute.Terminal, "Terminal", Icons.Filled.Terminal, "nav_terminal"),
    NavDestinationSpec(NrRoute.Logs, "Logs", Icons.Filled.ListAlt, "nav_logs"),
    NavDestinationSpec(NrRoute.Roadmap, "Roadmap", Icons.Filled.Map, "nav_roadmap"),
    NavDestinationSpec(NrRoute.Settings, "Settings", Icons.Filled.Settings, "nav_settings")
)

private val CompactBottomDestinations = AllNineDestinations.take(5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NrSuiteApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val accents = LocalNrAccents.current

    val factory = remember(container) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when (modelClass) {
                    DashboardViewModel::class.java -> DashboardViewModel(container) as T
                    WifiViewModel::class.java -> WifiViewModel(container) as T
                    BleViewModel::class.java -> BleViewModel(container) as T
                    DevicesViewModel::class.java -> DevicesViewModel(container) as T
                    PcapViewModel::class.java -> PcapViewModel(container) as T
                    IrViewModel::class.java -> IrViewModel(container) as T
                    FirmwareViewModel::class.java -> FirmwareViewModel(container) as T
                    SensorsViewModel::class.java -> SensorsViewModel(container) as T
                    StorageViewModel::class.java -> StorageViewModel(container) as T
                    TerminalViewModel::class.java -> TerminalViewModel(container) as T
                    LogsViewModel::class.java -> LogsViewModel(container) as T
                    SettingsViewModel::class.java -> SettingsViewModel(container) as T
                    WiFiScannerViewModel::class.java -> WiFiScannerViewModel(container) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
                }
            }
        }
    }

    fun navigateTopLevel(route: NrRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isSubTool = currentDestination?.hasRoute<NrRoute.WiFiScanner>() == true ||
        currentDestination?.hasRoute<NrRoute.PcapInspector>() == true ||
        currentDestination?.hasRoute<NrRoute.IrLibrary>() == true ||
        currentDestination?.hasRoute<NrRoute.FirmwareManager>() == true ||
        currentDestination?.hasRoute<NrRoute.Sensors>() == true ||
        currentDestination?.hasRoute<NrRoute.StorageBrowser>() == true

    val currentTitle = when {
        currentDestination?.hasRoute<NrRoute.Home>() == true -> "NRSuite PRO"
        currentDestination?.hasRoute<NrRoute.Wifi>() == true -> "Wi-Fi Recon & Defense"
        currentDestination?.hasRoute<NrRoute.WiFiScanner>() == true -> "WiFi Scanner"
        currentDestination?.hasRoute<NrRoute.Ble>() == true -> "BLE Scanner & GATT"
        currentDestination?.hasRoute<NrRoute.Devices>() == true -> "ESP32 Devices & Serial"
        currentDestination?.hasRoute<NrRoute.Tools>() == true -> "Security Toolkit"
        currentDestination?.hasRoute<NrRoute.Terminal>() == true -> "Secure SSH Terminal"
        currentDestination?.hasRoute<NrRoute.Logs>() == true -> "Runtime & Audit Logs"
        currentDestination?.hasRoute<NrRoute.Roadmap>() == true -> "Roadmap (v1.0 → v1.3)"
        currentDestination?.hasRoute<NrRoute.Settings>() == true -> "Settings & Permissions"
        currentDestination?.hasRoute<NrRoute.PcapInspector>() == true -> "PCAP Inspector"
        currentDestination?.hasRoute<NrRoute.IrLibrary>() == true -> "IR Remote Library"
        currentDestination?.hasRoute<NrRoute.FirmwareManager>() == true -> "Firmware Verification"
        currentDestination?.hasRoute<NrRoute.Sensors>() == true -> "Sensors & LD2450 Radar"
        currentDestination?.hasRoute<NrRoute.StorageBrowser>() == true -> "Storage & Workspace"
        else -> "NRSuite PRO"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                    Text(
                        text = "NRSuite PRO",
                        style = MaterialTheme.typography.headlineMedium,
                        color = accents.cyan,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                    Text(
                        text = "Wireless Intelligence. Secure Connectivity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                    AllNineDestinations.forEach { dest ->
                        val selected = currentDestination?.hasRoute(dest.route::class) == true
                        NavigationDrawerItem(
                            label = { Text(dest.label) },
                            selected = selected,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateTopLevel(dest.route)
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = currentTitle,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            if (isSubTool) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            } else if (!useRail) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu")
                                }
                            }
                        },
                        actions = {
                            if (!useRail && !isSubTool) {
                                IconButton(
                                    onClick = { navigateTopLevel(NrRoute.Terminal) },
                                    modifier = Modifier.testTag("topbar_terminal_button")
                                ) {
                                    Icon(Icons.Filled.Terminal, contentDescription = "SSH Terminal")
                                }
                                IconButton(
                                    onClick = { navigateTopLevel(NrRoute.Logs) },
                                    modifier = Modifier.testTag("topbar_logs_button")
                                ) {
                                    Icon(Icons.Filled.ListAlt, contentDescription = "Logs")
                                }
                                IconButton(
                                    onClick = { navigateTopLevel(NrRoute.Settings) },
                                    modifier = Modifier.testTag("topbar_settings_button")
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Settings")
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                            CompactBottomDestinations.forEach { dest ->
                                val selected = currentDestination?.hasRoute(dest.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                        ) {
                            AllNineDestinations.forEach { dest ->
                                val selected = currentDestination?.hasRoute(dest.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = NrRoute.Home,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        composable<NrRoute.Home> {
                            val vm: DashboardViewModel = viewModel(factory = factory)
                            DashboardScreen(
                                viewModel = vm,
                                onNavigate = { route ->
                                    if (AllNineDestinations.any { it.route == route }) {
                                        navigateTopLevel(route)
                                    } else {
                                        navController.navigate(route) { launchSingleTop = true }
                                    }
                                }
                            )
                        }
                        composable<NrRoute.WiFiScanner> {
                            val vm: WiFiScannerViewModel = viewModel(factory = factory)
                            WiFiScannerScreen(vm)
                        }
                        composable<NrRoute.Wifi> {
                            val vm: WifiViewModel = viewModel(factory = factory)
                            WifiScreen(vm)
                        }
                        composable<NrRoute.Ble> {
                            val vm: BleViewModel = viewModel(factory = factory)
                            BleScreen(vm)
                        }
                        composable<NrRoute.Devices> {
                            val vm: DevicesViewModel = viewModel(factory = factory)
                            DevicesScreen(vm)
                        }
                        composable<NrRoute.Tools> {
                            ToolsHubScreen(onNavigate = { route -> navController.navigate(route) })
                        }
                        composable<NrRoute.Terminal> {
                            val vm: TerminalViewModel = viewModel(factory = factory)
                            TerminalScreen(vm)
                        }
                        composable<NrRoute.Logs> {
                            val vm: LogsViewModel = viewModel(factory = factory)
                            LogsScreen(vm)
                        }
                        composable<NrRoute.Roadmap> {
                            RoadmapScreen()
                        }
                        composable<NrRoute.Settings> {
                            val vm: SettingsViewModel = viewModel(factory = factory)
                            SettingsScreen(vm)
                        }
                        composable<NrRoute.PcapInspector> {
                            val vm: PcapViewModel = viewModel(factory = factory)
                            PcapScreen(vm)
                        }
                        composable<NrRoute.IrLibrary> {
                            val vm: IrViewModel = viewModel(factory = factory)
                            IrScreen(vm)
                        }
                        composable<NrRoute.FirmwareManager> {
                            val vm: FirmwareViewModel = viewModel(factory = factory)
                            FirmwareScreen(vm)
                        }
                        composable<NrRoute.Sensors> {
                            val vm: SensorsViewModel = viewModel(factory = factory)
                            SensorsScreen(vm)
                        }
                        composable<NrRoute.StorageBrowser> {
                            val vm: StorageViewModel = viewModel(factory = factory)
                            StorageScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
