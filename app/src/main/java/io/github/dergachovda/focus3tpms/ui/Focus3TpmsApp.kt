package io.github.dergachovda.focus3tpms.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dergachovda.focus3tpms.BuildConfig
import io.github.dergachovda.focus3tpms.data.SharedPreferencesSettingsRepository
import io.github.dergachovda.focus3tpms.logging.AppTelemetryInfo
import io.github.dergachovda.focus3tpms.logging.RotatingFileLogStore
import io.github.dergachovda.focus3tpms.ui.components.CarTpmsDashboard
import io.github.dergachovda.focus3tpms.ui.screens.AdapterScreen
import io.github.dergachovda.focus3tpms.ui.screens.ObdLogScreen
import io.github.dergachovda.focus3tpms.ui.screens.SettingsScreen
import io.github.dergachovda.focus3tpms.update.AppUpdaterProvider
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Focus3TpmsApp(
    viewModel: TpmsViewModel = viewModel(factory = rememberTpmsViewModelFactory()),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isExiting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        tryAutoConnectOnLaunch(context, viewModel)
        viewModel.checkForUpdatesOnLaunchIfEnabled()
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegrounded()
                    viewModel.refreshInstallPermissionState()
                }
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun navigateBack() {
        val shouldReopenMenu = viewModel.navigateBackToDashboard()
        if (shouldReopenMenu) {
            scope.launch { drawerState.open() }
        }
    }

    BackHandler(enabled = drawerState.isOpen || state.activeTab != AppTab.DASHBOARD) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            navigateBack()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Focus 3 TPMS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Text(
                    text = state.activeAdapterName ?: state.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                AppTab.entries.forEach { tab ->
                    NavigationDrawerItem(
                        icon = { Icon(tab.icon(), contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        selected = state.activeTab == tab,
                        onClick = {
                            viewModel.selectTab(tab, fromMenu = tab != AppTab.DASHBOARD)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                NavigationDrawerItem(
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Exit",
                        )
                    },
                    label = { Text("Exit") },
                    selected = false,
                    onClick = {
                        if (!isExiting) {
                            isExiting = true
                            scope.launch {
                                drawerState.close()
                                viewModel.shutdownForExit()
                                context.findActivity()?.finishAndRemoveTask()
                            }
                        }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        },
    ) {
        if (state.activeTab == AppTab.DASHBOARD) {
            CarTpmsDashboard(
                state = state,
                onOpenMenu = { scope.launch { drawerState.open() } },
                onOpenAdapterPicker = { viewModel.selectTab(AppTab.ADAPTER, fromMenu = false) },
                onRetryConnection = viewModel::retryLastConnection,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        title = { Text(state.activeTab.label) },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                )
                            }
                        },
                    )
                },
            ) { innerPadding ->
                when (state.activeTab) {
                    AppTab.ADAPTER -> AdapterScreen(
                        state = state,
                        onSelectMockScenario = viewModel::setMockScenario,
                        onConnectMock = viewModel::connectMock,
                        onConnectBluetooth = viewModel::connectBluetoothDevice,
                        onDisconnect = viewModel::disconnect,
                        onRetry = viewModel::retryConnection,
                        modifier = Modifier.padding(innerPadding),
                    )
                    AppTab.LOG -> ObdLogScreen(
                        logs = state.logs,
                        onClearLogs = viewModel::clearLogs,
                        modifier = Modifier.padding(innerPadding),
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        settings = state.settings,
                        isConnected = state.connectionStatus == ConnectionStatus.CONNECTED,
                        logStoreStats = state.logStoreStats,
                        updateSupported = state.updateSupported,
                        updateState = state.updateState,
                        onUnitSelected = viewModel::setUnit,
                        onPollingIntervalSelected = viewModel::setPollingInterval,
                        onKeepScreenOnChanged = viewModel::setKeepScreenOnWhenConnected,
                        onAutoConnectLastAdapterChanged = viewModel::setAutoConnectLastAdapter,
                        onThresholdsSaved = viewModel::updateThresholds,
                        onObdConfigSaved = viewModel::updateObdConfig,
                        onObdConfigSaveAndReconnect = viewModel::saveObdConfigAndReconnect,
                        onDebugLoggingChanged = viewModel::setDebugLoggingEnabled,
                        onLogRetentionDaysSelected = viewModel::setLogRetentionDays,
                        onMaskMacOnExportChanged = viewModel::setMaskMacOnExport,
                        onCheckUpdatesOnLaunchChanged = viewModel::setCheckUpdatesOnLaunch,
                        onIncludePreReleasesChanged = viewModel::setIncludePreReleases,
                        onClearStoredLogs = viewModel::clearStoredLogs,
                        onExportLogsZip = viewModel::exportLogsZip,
                        onCheckForUpdates = viewModel::checkForUpdates,
                        onDownloadAndInstallUpdate = viewModel::downloadAndInstallUpdate,
                        onInstallReadyUpdate = viewModel::installReadyUpdate,
                        onOpenInstallPermissionSettings = viewModel::openInstallPermissionSettings,
                        onOpenUpdateInBrowser = viewModel::openUpdateInBrowser,
                        onResetDefaults = viewModel::resetDefaults,
                        modifier = Modifier.padding(innerPadding),
                    )
                    AppTab.DASHBOARD -> Unit
                }
            }
        }
    }
}

@Composable
private fun rememberTpmsViewModelFactory(): ViewModelProvider.Factory {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TpmsViewModel(
                    settingsRepository = SharedPreferencesSettingsRepository(context),
                    localLogStore = RotatingFileLogStore(
                        logDir = File(context.filesDir, "obd_logs"),
                        exportDir = File(context.cacheDir, "shared_logs"),
                    ),
                    appTelemetry = AppTelemetryInfo(
                        appVersionName = BuildConfig.VERSION_NAME,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        buildType = BuildConfig.BUILD_TYPE,
                        androidRelease = Build.VERSION.RELEASE ?: "unknown",
                        sdkInt = Build.VERSION.SDK_INT,
                        deviceModel = AppTelemetryInfo.formatDeviceModel(Build.MANUFACTURER, Build.MODEL),
                    ),
                    appUpdater = AppUpdaterProvider.create(context),
                ) as T
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun AppTab.icon(): ImageVector = when (this) {
    AppTab.DASHBOARD -> Icons.Filled.DirectionsCar
    AppTab.ADAPTER -> Icons.Filled.Bluetooth
    AppTab.LOG -> Icons.Filled.Terminal
    AppTab.SETTINGS -> Icons.Filled.Settings
}

@SuppressLint("MissingPermission")
private fun tryAutoConnectOnLaunch(context: Context, viewModel: TpmsViewModel) {
    val settings = viewModel.uiState.value.settings
    if (!settings.autoConnectLastAdapter || settings.lastAdapterAddress.isNullOrBlank()) return

    val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    if (!hasPermission) return

    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = manager?.adapter ?: return
    if (!adapter.isEnabled) return

    val bondedDevices = runCatching { adapter.bondedDevices.orEmpty().toList() }
        .getOrDefault(emptyList())
    if (bondedDevices.isNotEmpty()) {
        viewModel.autoConnectIfEnabled(bondedDevices)
    }
}
