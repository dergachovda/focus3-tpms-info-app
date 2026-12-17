package io.github.dergachovda.focus3tpms.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dergachovda.focus3tpms.ui.components.CarTpmsDashboard
import io.github.dergachovda.focus3tpms.ui.screens.AdapterScreen
import io.github.dergachovda.focus3tpms.ui.screens.ObdLogScreen
import io.github.dergachovda.focus3tpms.ui.screens.SettingsScreen

@Composable
fun Focus3TpmsApp(
    viewModel: TpmsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val content: @Composable (Modifier) -> Unit = { contentModifier ->
        when (state.activeTab) {
            AppTab.DASHBOARD -> CarTpmsDashboard(
                state = state,
                onUnitSelected = viewModel::setUnit,
                onQuickConnectMock = { viewModel.connectMock() },
                onDisconnect = viewModel::disconnect,
                onOpenAdapterPicker = { viewModel.selectTab(AppTab.ADAPTER) },
                modifier = contentModifier,
            )
            AppTab.ADAPTER -> AdapterScreen(
                state = state,
                onSelectMockScenario = viewModel::setMockScenario,
                onConnectMock = viewModel::connectMock,
                onConnectBluetooth = viewModel::connectBluetoothDevice,
                onDisconnect = viewModel::disconnect,
                modifier = contentModifier,
            )
            AppTab.LOG -> ObdLogScreen(
                logs = state.logs,
                onClearLogs = viewModel::clearLogs,
                modifier = contentModifier,
            )
            AppTab.SETTINGS -> SettingsScreen(
                settings = state.settings,
                onUnitSelected = viewModel::setUnit,
                onPollingIntervalSelected = viewModel::setPollingInterval,
                onThresholdsSaved = viewModel::updateThresholds,
                onObdConfigSaved = viewModel::updateObdConfig,
                modifier = contentModifier,
            )
        }
    }

    if (isLandscape) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                NavigationRail {
                    AppTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = state.activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tab.icon(), contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = state.activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tab.icon(), contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            content(Modifier.padding(innerPadding))
        }
    }
}

private fun AppTab.icon(): ImageVector = when (this) {
    AppTab.DASHBOARD -> Icons.Filled.DirectionsCar
    AppTab.ADAPTER -> Icons.Filled.Bluetooth
    AppTab.LOG -> Icons.Filled.Terminal
    AppTab.SETTINGS -> Icons.Filled.Settings
}
