package io.github.dergachovda.focus3tpms.ui

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dergachovda.focus3tpms.data.InMemorySettingsRepository
import io.github.dergachovda.focus3tpms.data.SettingsRepository
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.logging.LocalLogStore
import io.github.dergachovda.focus3tpms.logging.NoOpLocalLogStore
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.BluetoothClassicTransport
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class TpmsViewModel(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val settingsRepository: SettingsRepository = InMemorySettingsRepository(),
    private val localLogStore: LocalLogStore = NoOpLocalLogStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TpmsUiState(settings = settingsRepository.load()),
    )
    val uiState: StateFlow<TpmsUiState> = _uiState.asStateFlow()

    private sealed interface ConnectionTarget {
        data class Mock(val scenario: MockScenario) : ConnectionTarget
        data class Bluetooth(val device: BluetoothDevice, val displayName: String) : ConnectionTarget
        data class Direct(val transport: ObdTransport, val isMock: Boolean) : ConnectionTarget
    }

    private var activeTransport: ObdTransport? = null
    private var lastConnectionTarget: ConnectionTarget? = null
    private var pollingJob: Job? = null
    private var nextLogId: Long = 1L

    init {
        viewModelScope.launch(ioDispatcher) {
            localLogStore.pruneExpired(_uiState.value.settings.logRetentionDays)
            refreshLogStoreStats()
        }
    }

    private inline fun updateSettings(transform: (TpmsSettings) -> TpmsSettings) {
        var updatedSettings: TpmsSettings? = null
        _uiState.update { state ->
            val next = transform(state.settings)
            updatedSettings = next
            state.copy(settings = next)
        }
        updatedSettings?.let(settingsRepository::save)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setUnit(unit: PressureUnit) {
        updateSettings { it.copy(unit = unit) }
    }

    fun setPollingInterval(intervalMillis: Long) {
        val clamped = intervalMillis.coerceIn(500L, 15_000L)
        updateSettings { it.copy(pollingIntervalMillis = clamped) }
    }

    fun setKeepScreenOnWhenConnected(enabled: Boolean) {
        updateSettings { it.copy(keepScreenOnWhenConnected = enabled) }
    }

    fun setAutoConnectLastAdapter(enabled: Boolean) {
        updateSettings { it.copy(autoConnectLastAdapter = enabled) }
    }

    fun setDebugLoggingEnabled(enabled: Boolean) {
        updateSettings { it.copy(debugLoggingEnabled = enabled) }
    }

    fun setLogRetentionDays(days: Int) {
        val validDays = days.coerceIn(1, 365)
        updateSettings { it.copy(logRetentionDays = validDays) }
        viewModelScope.launch(ioDispatcher) {
            localLogStore.pruneExpired(validDays)
            refreshLogStoreStats()
        }
    }

    fun setMaskMacOnExport(enabled: Boolean) {
        updateSettings { it.copy(maskMacOnExport = enabled) }
    }

    fun clearStoredLogs() {
        viewModelScope.launch(ioDispatcher) {
            localLogStore.clear()
            refreshLogStoreStats()
        }
    }

    suspend fun exportLogsZip(): File? = withContext(ioDispatcher) {
        localLogStore.exportZip(maskMacAddresses = _uiState.value.settings.maskMacOnExport)
    }

    private fun refreshLogStoreStats() {
        val stats = localLogStore.stats()
        _uiState.update { it.copy(logStoreStats = stats) }
    }

    fun updateThresholds(lowBar: Double, warningLowBar: Double, highBar: Double) {
        val valid = runCatching {
            PressureThresholds(lowBar = lowBar, warningLowBar = warningLowBar, highBar = highBar)
        }.getOrNull() ?: return
        updateSettings { it.copy(thresholds = valid) }
    }

    fun updateObdConfig(header: String, protocolCommand: String) {
        val cleanHeader = header.trim().uppercase().ifEmpty { "726" }
        val cleanProtocol = protocolCommand.trim().uppercase().ifEmpty { Elm327Client.DEFAULT_PROTOCOL_COMMAND }
        updateSettings {
            it.copy(
                obdHeader = cleanHeader,
                protocolCommand = cleanProtocol,
            )
        }
    }

    fun resetDefaults() {
        updateSettings { TpmsSettings() }
    }

    fun saveObdConfigAndReconnect(header: String, protocolCommand: String) {
        updateObdConfig(header, protocolCommand)
        val state = _uiState.value
        val isActiveSession = state.connectionStatus == ConnectionStatus.CONNECTED ||
            state.connectionStatus == ConnectionStatus.CONNECTING
        if (!isActiveSession) return

        if (state.isMockMode) {
            connectMock(state.mockScenario)
        } else {
            when (val target = lastConnectionTarget) {
                is ConnectionTarget.Mock -> connectMock(target.scenario)
                is ConnectionTarget.Bluetooth -> connectBluetoothDevice(target.device, target.displayName)
                is ConnectionTarget.Direct -> startSession(transport = target.transport, isMock = target.isMock)
                null -> activeTransport?.let { startSession(transport = it, isMock = false) }
            }
        }
    }

    fun setMockScenario(scenario: MockScenario) {
        val wasMockConnected = _uiState.value.isMockMode &&
            _uiState.value.connectionStatus == ConnectionStatus.CONNECTED
        _uiState.update { it.copy(mockScenario = scenario) }
        if (wasMockConnected) {
            connectMock(scenario)
        }
    }

    fun connectMock(scenario: MockScenario = _uiState.value.mockScenario) {
        val pressures = when (scenario) {
            MockScenario.NORMAL -> MockObdTransport.DEFAULT_PRESSURES_BAR
            MockScenario.LOW_REAR_RIGHT -> mapOf(
                Wheel.FRONT_LEFT to 2.22,
                Wheel.FRONT_RIGHT to 2.20,
                Wheel.REAR_RIGHT to 1.75,
                Wheel.REAR_LEFT to 2.02,
            )
            MockScenario.SLEEPING_SENSOR -> mapOf(
                Wheel.FRONT_LEFT to 2.20,
                Wheel.FRONT_RIGHT to null,
                Wheel.REAR_RIGHT to 2.16,
                Wheel.REAR_LEFT to 2.18,
            )
        }
        lastConnectionTarget = ConnectionTarget.Mock(scenario)
        val transport = MockObdTransport(
            wheelPressuresBar = pressures,
            responseDelayMillis = 40L,
            enableDrift = true,
        )
        _uiState.update { it.copy(mockScenario = scenario) }
        startSessionInternal(transport = transport, isMock = true)
    }

    fun connectBluetoothDevice(device: BluetoothDevice, displayName: String) {
        lastConnectionTarget = ConnectionTarget.Bluetooth(device, displayName)
        val transport = BluetoothClassicTransport(
            device = device,
            deviceDisplayName = displayName,
        )
        val address = runCatching { device.address }.getOrNull()
        startSessionInternal(
            transport = transport,
            isMock = false,
            adapterAddress = address,
            onConnected = {
                if (!address.isNullOrBlank()) {
                    updateSettings {
                        it.copy(
                            lastAdapterAddress = address,
                            lastAdapterName = displayName,
                        )
                    }
                }
            },
        )
    }

    fun autoConnectIfEnabled(
        bondedDevices: List<BluetoothDevice>,
        nameResolver: (BluetoothDevice) -> String = { device ->
            runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Unknown BT Device" }
        },
    ) {
        val state = _uiState.value
        if (!state.settings.autoConnectLastAdapter) return
        if (state.connectionStatus != ConnectionStatus.DISCONNECTED) return
        val targetAddress = state.settings.lastAdapterAddress?.trim()?.ifEmpty { null } ?: return
        val match = bondedDevices.firstOrNull { device ->
            runCatching { device.address }.getOrNull()
                ?.equals(targetAddress, ignoreCase = true) == true
        } ?: return
        connectBluetoothDevice(match, nameResolver(match))
    }

    fun retryConnection() = retryLastConnection()

    fun retryLastConnection() {
        when (val target = lastConnectionTarget) {
            is ConnectionTarget.Mock -> connectMock(target.scenario)
            is ConnectionTarget.Bluetooth -> connectBluetoothDevice(target.device, target.displayName)
            is ConnectionTarget.Direct -> startSession(transport = target.transport, isMock = target.isMock)
            null -> Unit
        }
    }

    fun startSession(
        transport: ObdTransport,
        isMock: Boolean,
        adapterAddress: String? = null,
        onConnected: (() -> Unit)? = null,
    ) {
        lastConnectionTarget = ConnectionTarget.Direct(transport, isMock)
        startSessionInternal(
            transport = transport,
            isMock = isMock,
            adapterAddress = adapterAddress,
            onConnected = onConnected,
        )
    }

    private fun startSessionInternal(
        transport: ObdTransport,
        isMock: Boolean,
        adapterAddress: String? = null,
        onConnected: (() -> Unit)? = null,
    ) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch(ioDispatcher) {
            runCatching { activeTransport?.disconnect() }
            activeTransport = transport

            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.CONNECTING,
                    activeAdapterName = transport.name,
                    activeAdapterAddress = adapterAddress,
                    lastAdapterName = transport.name,
                    canRetry = lastConnectionTarget != null,
                    isMockMode = isMock,
                    statusMessage = "Connecting to ${transport.name}...",
                )
            }

            try {
                transport.connect()
                val settings = _uiState.value.settings
                val client = Elm327Client(
                    transport = transport,
                    obdHeader = settings.obdHeader,
                    protocolCommand = settings.protocolCommand,
                    clock = clock,
                    onLog = ::appendLog,
                )
                val adapterBanner = client.initialize()
                onConnected?.invoke()
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = "Connected • $adapterBanner",
                        activeTab = AppTab.DASHBOARD,
                    )
                }

                while (isActive) {
                    val snapshot = client.readAllWheels()
                    _uiState.update { it.copy(snapshot = snapshot) }
                    delay(_uiState.value.settings.pollingIntervalMillis)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appendLog(
                    ObdLogEntry(
                        timestampMillis = clock(),
                        direction = ObdLogEntry.Direction.ERROR,
                        payload = e.message ?: "Connection error",
                    ),
                )
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.ERROR,
                        statusMessage = e.message ?: "Connection failed",
                    )
                }
                runCatching { transport.disconnect() }
            }
        }
    }

    fun disconnect() {
        pollingJob?.cancel()
        pollingJob = null
        val transportToClose = activeTransport
        activeTransport = null

        viewModelScope.launch(ioDispatcher) {
            runCatching { transportToClose?.disconnect() }
        }
        appendLog(
            ObdLogEntry(
                timestampMillis = clock(),
                direction = ObdLogEntry.Direction.INFO,
                payload = "Disconnected",
            ),
        )
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                activeAdapterName = null,
                activeAdapterAddress = null,
                isMockMode = false,
                statusMessage = "Disconnected",
            )
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    @Synchronized
    private fun appendLog(entry: ObdLogEntry) {
        val assigned = entry.copy(id = nextLogId++)
        var includeRaw = false
        _uiState.update { state ->
            includeRaw = state.settings.debugLoggingEnabled
            val updated = (state.logs + assigned).takeLast(MAX_LOG_ENTRIES)
            state.copy(logs = updated)
        }
        viewModelScope.launch(ioDispatcher) {
            localLogStore.write(assigned, includeRawTraffic = includeRaw)
            refreshLogStoreStats()
        }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 200
    }
}

internal val LIKELY_OBD_KEYWORDS = listOf(
    "obd",
    "elm",
    "vlinker",
    "vgate",
    "obdlink",
    "carista",
    "konnwei",
    "viecar",
)

internal fun isLikelyObdAdapter(name: String): Boolean {
    val lower = name.lowercase()
    return LIKELY_OBD_KEYWORDS.any { lower.contains(it) }
}

internal fun sortPairedAdapters(
    devices: List<PairedDeviceUi>,
    lastAdapterAddress: String?,
): List<PairedDeviceUi> {
    val normalizedLast = lastAdapterAddress?.trim()?.uppercase()?.ifEmpty { null }
    return devices.sortedWith(
        compareByDescending<PairedDeviceUi> {
            normalizedLast != null && it.address.trim().uppercase() == normalizedLast
        }
            .thenByDescending { isLikelyObdAdapter(it.name) }
            .thenBy { it.name.lowercase() }
            .thenBy { it.address.uppercase() },
    )
}

internal fun findMatchingAdapter(
    devices: List<PairedDeviceUi>,
    targetAddress: String?,
): PairedDeviceUi? {
    val normalizedTarget = targetAddress?.trim()?.uppercase()?.ifEmpty { null } ?: return null
    return devices.firstOrNull { it.address.trim().uppercase() == normalizedTarget }
}
