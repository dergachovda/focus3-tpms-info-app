package io.github.dergachovda.focus3tpms.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.dergachovda.focus3tpms.ui.ConnectionStatus
import io.github.dergachovda.focus3tpms.ui.MockScenario
import io.github.dergachovda.focus3tpms.ui.PairedDeviceUi
import io.github.dergachovda.focus3tpms.ui.TpmsUiState
import io.github.dergachovda.focus3tpms.ui.isLikelyObdAdapter
import io.github.dergachovda.focus3tpms.ui.sortPairedAdapters

private enum class BluetoothState {
    NO_PERMISSION,
    BLUETOOTH_OFF,
    NO_PAIRED_DEVICES,
    READY,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdapterScreen(
    state: TpmsUiState,
    onSelectMockScenario: (MockScenario) -> Unit,
    onConnectMock: (MockScenario) -> Unit,
    onConnectBluetooth: (BluetoothDevice, String) -> Unit,
    onDisconnect: () -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var hasBtPermission by remember { mutableStateOf(hasBluetoothConnectPermission(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasBtPermission = hasBluetoothConnectPermission(context)
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasBtPermission = results.values.all { it } || hasBluetoothConnectPermission(context)
        refreshTrigger++
    }

    val isBluetoothEnabled = remember(hasBtPermission, refreshTrigger) {
        isBluetoothAdapterEnabled(context)
    }

    val pairedDevices = remember(hasBtPermission, isBluetoothEnabled, refreshTrigger) {
        if (hasBtPermission && isBluetoothEnabled) loadBondedDevices(context) else emptyList()
    }

    val sortedDevices = remember(pairedDevices, state.settings.lastAdapterAddress) {
        val byAddress = pairedDevices.associateBy { it.address.uppercase() }
        val uiList = pairedDevices.map { device ->
            PairedDeviceUi(name = safeDeviceName(device), address = device.address)
        }
        sortPairedAdapters(uiList, state.settings.lastAdapterAddress)
            .mapNotNull { byAddress[it.address.uppercase()] }
    }

    val bluetoothState = when {
        !hasBtPermission -> BluetoothState.NO_PERMISSION
        !isBluetoothEnabled -> BluetoothState.BLUETOOTH_OFF
        sortedDevices.isEmpty() -> BluetoothState.NO_PAIRED_DEVICES
        else -> BluetoothState.READY
    }

    val isConnecting = state.connectionStatus == ConnectionStatus.CONNECTING

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.connectionStatus != ConnectionStatus.DISCONNECTED) {
            item(key = "connection_status_card") {
                ConnectionStatusCard(
                    state = state,
                    onDisconnect = onDisconnect,
                    onRetry = onRetry,
                )
            }
        }

        item(key = "paired_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Paired Bluetooth OBD-II Adapters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { openBluetoothSettings(context) }) {
                        Text("Pair New")
                    }
                    if (hasBtPermission) {
                        OutlinedButton(onClick = { refreshTrigger++ }) {
                            Text("Refresh")
                        }
                    }
                }
            }
        }

        when (bluetoothState) {
            BluetoothState.NO_PERMISSION -> {
                item(key = "bt_no_permission") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Bluetooth permission is required to list paired ELM327 / vLinker adapters.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.BLUETOOTH_CONNECT,
                                                Manifest.permission.BLUETOOTH_SCAN,
                                            ),
                                        )
                                    } else {
                                        hasBtPermission = true
                                    }
                                },
                            ) {
                                Text("Grant Bluetooth Permission")
                            }
                        }
                    }
                }
            }

            BluetoothState.BLUETOOTH_OFF -> {
                item(key = "bt_off") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Bluetooth is turned off",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Enable Bluetooth in Android settings to connect to your ELM327 or Vgate vLinker FD+ adapter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { openBluetoothSettings(context) }) {
                                Text("Open Bluetooth Settings")
                            }
                        }
                    }
                }
            }

            BluetoothState.NO_PAIRED_DEVICES -> {
                item(key = "bt_no_paired") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "No paired Bluetooth devices found.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Pair your ELM327 or Vgate vLinker FD+ in Android Bluetooth settings first, then return here or tap Refresh.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { openBluetoothSettings(context) }) {
                                Text("Open Bluetooth Settings")
                            }
                        }
                    }
                }
            }

            BluetoothState.READY -> {
                items(sortedDevices, key = { it.address }) { device ->
                    val displayName = safeDeviceName(device)
                    val isThisDevice = !state.isMockMode &&
                        state.activeAdapterAddress != null &&
                        state.activeAdapterAddress.equals(device.address, ignoreCase = true) &&
                        (state.connectionStatus == ConnectionStatus.CONNECTING ||
                            state.connectionStatus == ConnectionStatus.CONNECTED)
                    val isThisConnecting = isThisDevice && state.connectionStatus == ConnectionStatus.CONNECTING
                    val isThisConnected = isThisDevice && state.connectionStatus == ConnectionStatus.CONNECTED
                    val isLastUsed = state.settings.lastAdapterAddress
                        ?.equals(device.address, ignoreCase = true) == true
                    val isLikelyObd = isLikelyObdAdapter(displayName)

                    val badgeText = when {
                        isThisConnecting -> "Connecting"
                        isThisConnected -> "Connected"
                        isLastUsed -> "Last used"
                        isLikelyObd -> "OBD"
                        else -> null
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isConnecting) {
                                onConnectBluetooth(device, displayName)
                            },
                        border = if (isThisDevice) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        colors = if (isThisDevice) {
                            CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                            )
                        } else {
                            CardDefaults.cardColors()
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (badgeText != null) {
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (isThisDevice) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            },
                                        ) {
                                            Text(
                                                text = badgeText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isThisDevice) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = device.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (isThisConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { onConnectBluetooth(device, displayName) },
                                    enabled = !isConnecting,
                                ) {
                                    Text(if (isThisConnected) "Reconnect" else "Connect")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "mock_simulator_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Offline Mock Simulator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Test Focus 3 TPMS parsing and UI without an OBD-II adapter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MockScenario.entries.forEach { scenario ->
                            FilterChip(
                                selected = state.mockScenario == scenario,
                                onClick = { onSelectMockScenario(scenario) },
                                label = { Text(scenario.label) },
                            )
                        }
                    }

                    Text(
                        text = state.mockScenario.description,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = { onConnectMock(state.mockScenario) },
                        enabled = !isConnecting,
                    ) {
                        Text(
                            if (state.isMockMode && state.connectionStatus == ConnectionStatus.CONNECTED) {
                                "Restart Mock"
                            } else {
                                "Start Mock"
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusCard(
    state: TpmsUiState,
    onDisconnect: () -> Unit,
    onRetry: () -> Unit,
) {
    val isConnecting = state.connectionStatus == ConnectionStatus.CONNECTING
    val isConnected = state.connectionStatus == ConnectionStatus.CONNECTED
    val isError = state.connectionStatus == ConnectionStatus.ERROR

    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
        isConnected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.activeAdapterName ?: when {
                            isError -> "Connection Error"
                            isConnecting -> "Connecting..."
                            else -> "Connected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    isConnected -> {
                        Button(onClick = onDisconnect) {
                            Text("Disconnect")
                        }
                    }
                    isConnecting -> {
                        OutlinedButton(onClick = onDisconnect) {
                            Text("Cancel")
                        }
                    }
                    isError -> {
                        Button(onClick = onRetry) {
                            Text("Retry")
                        }
                        OutlinedButton(onClick = onDisconnect) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }
    }
}

private fun openBluetoothSettings(context: Context) {
    val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun hasBluetoothConnectPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun isBluetoothAdapterEnabled(context: Context): Boolean {
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    return manager?.adapter?.isEnabled == true
}

@SuppressLint("MissingPermission")
private fun loadBondedDevices(context: Context): List<BluetoothDevice> {
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = manager?.adapter ?: return emptyList()
    if (!adapter.isEnabled) return emptyList()
    return runCatching {
        adapter.bondedDevices.orEmpty().toList()
    }.getOrDefault(emptyList())
}

@SuppressLint("MissingPermission")
private fun safeDeviceName(device: BluetoothDevice): String {
    return runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Unknown BT Device" }
}
