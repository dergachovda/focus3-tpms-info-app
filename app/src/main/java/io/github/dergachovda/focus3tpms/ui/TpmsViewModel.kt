package io.github.dergachovda.focus3tpms.ui

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.dergachovda.focus3tpms.BuildConfig
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.data.InMemorySettingsRepository
import io.github.dergachovda.focus3tpms.data.SettingsRepository
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.logging.AppTelemetryInfo
import io.github.dergachovda.focus3tpms.logging.LocalLogStore
import io.github.dergachovda.focus3tpms.logging.NoOpLocalLogStore
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.BluetoothClassicTransport
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import io.github.dergachovda.focus3tpms.update.AppUpdater
import io.github.dergachovda.focus3tpms.update.NoOpAppUpdater
import io.github.dergachovda.focus3tpms.update.UpdateRelease
import io.github.dergachovda.focus3tpms.update.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

class TpmsViewModel(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val settingsRepository: SettingsRepository = InMemorySettingsRepository(),
    private val localLogStore: LocalLogStore = NoOpLocalLogStore,
    private val appTelemetry: AppTelemetryInfo = AppTelemetryInfo(),
    private val appUpdater: AppUpdater = NoOpAppUpdater,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TpmsUiState(
            settings = settingsRepository.load(),
            updateSupported = appUpdater.isSupported,
        ),
    )
    val uiState: StateFlow<TpmsUiState> = _uiState.asStateFlow()

    private sealed interface ConnectionTarget {
        data class Mock(val scenario: MockScenario) : ConnectionTarget
        data class Bluetooth(val device: BluetoothDevice, val displayName: String) : ConnectionTarget
        data class Direct(val transport: ObdTransport, val isMock: Boolean) : ConnectionTarget
    }

    private data class PendingLogWrite(
        val entry: ObdLogEntry,
        val includeRawTraffic: Boolean,
    )

    private var activeTransport: ObdTransport? = null
    private var lastConnectionTarget: ConnectionTarget? = null
    private var pollingJob: Job? = null
    private var updateJob: Job? = null
    private var launchUpdateCheckStarted = false
    private var nextLogId: Long = 1L
    private val logWriteChannel = Channel<PendingLogWrite>(Channel.UNLIMITED)
    private val pollingIntervalChangedChannel = Channel<Unit>(Channel.CONFLATED)
    private val logWriterJob: Job = viewModelScope.launch(ioDispatcher) {
        localLogStore.pruneExpired(_uiState.value.settings.logRetentionDays)
        refreshLogStoreStats()
        for (request in logWriteChannel) {
            localLogStore.write(request.entry, includeRawTraffic = request.includeRawTraffic)
            refreshLogStoreStats()
        }
    }

    init {
        logInfo("App started | ${appTelemetry.formatSummary()}")
        logInfo("Settings loaded | ${formatSettingsSummary(_uiState.value.settings)}")
        if (appUpdater.isSupported) {
            appUpdater.cleanupCachedApks()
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

    fun selectTab(tab: AppTab, fromMenu: Boolean = false) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                openedFromMenu = tab != AppTab.DASHBOARD && fromMenu,
            )
        }
    }

    fun exitSettingsToDashboard() {
        _uiState.update {
            it.copy(
                activeTab = AppTab.DASHBOARD,
                openedFromMenu = false,
            )
        }
    }

    fun applySettings(updated: TpmsSettings, reconnectIfObdChanged: Boolean = true) {
        val previous = _uiState.value.settings
        val cleanHeader = updated.obdHeader.trim().uppercase().ifEmpty { Focus3TpmsConfig.OBD_HEADER }
        val cleanProtocol = updated.protocolCommand.trim().uppercase()
            .ifEmpty { Elm327Client.DEFAULT_PROTOCOL_COMMAND }
        val clampedPolling = TpmsSettings.clampPollingInterval(updated.pollingIntervalMillis)
        val clampedRetention = updated.logRetentionDays.coerceIn(
            AppConfig.logging.retentionMinDays,
            AppConfig.logging.retentionMaxDays,
        )
        val normalized = updated.copy(
            pollingIntervalMillis = clampedPolling,
            obdHeader = cleanHeader,
            protocolCommand = cleanProtocol,
            logRetentionDays = clampedRetention,
        )
        updateSettings { normalized }
        logInfo("Settings applied | ${formatSettingsSummary(normalized)}")

        if (clampedPolling != previous.pollingIntervalMillis) {
            pollingIntervalChangedChannel.trySend(Unit)
        }
        if (clampedRetention != previous.logRetentionDays) {
            viewModelScope.launch(ioDispatcher) {
                localLogStore.pruneExpired(clampedRetention)
                refreshLogStoreStats()
            }
        }
        val obdChanged = cleanHeader != previous.obdHeader || cleanProtocol != previous.protocolCommand
        if (reconnectIfObdChanged && obdChanged) {
            reconnectIfActiveSession()
        }
    }

    fun navigateBackToDashboard(): Boolean {
        val shouldReopenMenu = _uiState.value.openedFromMenu
        _uiState.update {
            it.copy(
                activeTab = AppTab.DASHBOARD,
                openedFromMenu = false,
            )
        }
        return shouldReopenMenu
    }

    fun onAppForegrounded() {
        logInfo("App foregrounded | status=${_uiState.value.connectionStatus}")
    }

    fun onAppBackgrounded() {
        logInfo("App backgrounded | status=${_uiState.value.connectionStatus}")
    }

    fun setUnit(unit: PressureUnit) {
        updateSettings { it.copy(unit = unit) }
        logInfo("Setting changed | unit=${unit.label}")
    }

    fun setPressureTextSize(size: PressureTextSize) {
        updateSettings { it.copy(pressureTextSize = size) }
        logInfo("Setting changed | textSize=${size.name}")
    }

    fun setDashboardBackground(style: DashboardBackgroundStyle) {
        updateSettings { it.copy(dashboardBackground = style) }
        logInfo("Setting changed | bg=${style.name}")
    }

    fun setCarColor(color: CarSilhouetteColor) {
        updateSettings { it.copy(carColor = color) }
        logInfo("Setting changed | carColor=${color.name}")
    }

    fun setPollingInterval(intervalMillis: Long) {
        val clamped = TpmsSettings.clampPollingInterval(intervalMillis)
        val previous = _uiState.value.settings.pollingIntervalMillis
        updateSettings { it.copy(pollingIntervalMillis = clamped) }
        logInfo("Setting changed | poll=${clamped}ms")
        if (clamped != previous) {
            pollingIntervalChangedChannel.trySend(Unit)
        }
    }

    fun setKeepScreenOnWhenConnected(enabled: Boolean) {
        updateSettings { it.copy(keepScreenOnWhenConnected = enabled) }
        logInfo("Setting changed | keepScreenOn=$enabled")
    }

    fun setAutoConnectLastAdapter(enabled: Boolean) {
        updateSettings { it.copy(autoConnectLastAdapter = enabled) }
        logInfo("Setting changed | autoConnect=$enabled")
    }

    fun setDebugLoggingEnabled(enabled: Boolean) {
        updateSettings { it.copy(debugLoggingEnabled = enabled) }
        logInfo("Setting changed | debugLog=$enabled")
    }

    fun setLogRetentionDays(days: Int) {
        val validDays = days.coerceIn(1, 365)
        updateSettings { it.copy(logRetentionDays = validDays) }
        logInfo("Setting changed | retention=${validDays}d")
        viewModelScope.launch(ioDispatcher) {
            localLogStore.pruneExpired(validDays)
            refreshLogStoreStats()
        }
    }

    fun setMaskMacOnExport(enabled: Boolean) {
        updateSettings { it.copy(maskMacOnExport = enabled) }
        logInfo("Setting changed | maskMac=$enabled")
    }

    fun setCheckUpdatesOnLaunch(enabled: Boolean) {
        updateSettings { it.copy(checkUpdatesOnLaunch = enabled) }
        logInfo("Setting changed | checkUpdatesOnLaunch=$enabled")
    }

    fun setIncludePreReleases(enabled: Boolean) {
        updateSettings { it.copy(includePreReleases = enabled) }
        logInfo("Setting changed | includePreReleases=$enabled")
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
        logInfo(
            "Setting changed | thresholds=${formatBar(valid.lowBar)}/${formatBar(valid.warningLowBar)}/${formatBar(valid.highBar)}",
        )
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
        logInfo("Setting changed | header=$cleanHeader proto=$cleanProtocol")
    }

    fun resetDefaults() {
        updateSettings { TpmsSettings() }
        logInfo("Settings reset to defaults | ${formatSettingsSummary(_uiState.value.settings)}")
    }

    fun saveObdConfigAndReconnect(header: String, protocolCommand: String) {
        updateObdConfig(header, protocolCommand)
        reconnectIfActiveSession()
    }

    private fun reconnectIfActiveSession() {
        val state = _uiState.value
        val isActiveSession = state.connectionStatus == ConnectionStatus.CONNECTED ||
            state.connectionStatus == ConnectionStatus.CONNECTING
        if (!isActiveSession) return

        if (state.isMockMode) {
            connectMock(state.mockScenario, trigger = "config-reconnect")
        } else {
            when (val target = lastConnectionTarget) {
                is ConnectionTarget.Mock -> connectMock(target.scenario, trigger = "config-reconnect")
                is ConnectionTarget.Bluetooth -> connectBluetoothDevice(target.device, target.displayName, trigger = "config-reconnect")
                is ConnectionTarget.Direct -> startSession(transport = target.transport, isMock = target.isMock, trigger = "config-reconnect")
                null -> activeTransport?.let { startSession(transport = it, isMock = false, trigger = "config-reconnect") }
            }
        }
    }

    fun checkForUpdatesOnLaunchIfEnabled() {
        if (!appUpdater.isSupported || launchUpdateCheckStarted) return
        val settings = _uiState.value.settings
        if (!settings.checkUpdatesOnLaunch) return
        launchUpdateCheckStarted = true

        updateJob = viewModelScope.launch {
            val result = appUpdater.checkForUpdates(
                currentVersionName = currentVersionName,
                includePreReleases = settings.includePreReleases,
            )
            if (result is UpdateState.Available) {
                _uiState.update { it.copy(updateState = result) }
            }
        }
    }

    fun checkForUpdates(includePreReleases: Boolean = _uiState.value.settings.includePreReleases) {
        if (!appUpdater.isSupported) return
        if (updateJob?.isActive == true) return

        updateJob = viewModelScope.launch {
            _uiState.update { it.copy(updateState = UpdateState.Checking) }
            val result = appUpdater.checkForUpdates(
                currentVersionName = currentVersionName,
                includePreReleases = includePreReleases,
            )
            _uiState.update { it.copy(updateState = result) }
        }
    }

    fun downloadAndInstallUpdate(release: UpdateRelease) {
        if (!appUpdater.isSupported) return
        if (updateJob?.isActive == true) return

        updateJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = UpdateState.Downloading(
                        release = release,
                        bytesDownloaded = 0L,
                        totalBytes = null,
                    ),
                )
            }
            val result = appUpdater.downloadAndVerify(release) { downloaded, total ->
                _uiState.update {
                    it.copy(
                        updateState = UpdateState.Downloading(
                            release = release,
                            bytesDownloaded = downloaded,
                            totalBytes = total,
                        ),
                    )
                }
            }
            _uiState.update { it.copy(updateState = result) }
            if (result is UpdateState.ReadyToInstall) {
                if (!appUpdater.launchInstaller(result.apkFile)) {
                    _uiState.update {
                        it.copy(
                            updateState = UpdateState.Error(
                                message = "Could not launch Android package installer",
                                releaseUrl = release.htmlUrl,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun installReadyUpdate() {
        when (val state = _uiState.value.updateState) {
            is UpdateState.ReadyToInstall -> {
                if (!appUpdater.launchInstaller(state.apkFile)) {
                    _uiState.update {
                        it.copy(
                            updateState = UpdateState.Error(
                                message = "Could not launch Android package installer",
                                releaseUrl = state.release.htmlUrl,
                            ),
                        )
                    }
                }
            }
            is UpdateState.NeedsInstallPermission -> {
                if (appUpdater.canRequestPackageInstalls()) {
                    _uiState.update {
                        it.copy(updateState = UpdateState.ReadyToInstall(state.release, state.apkFile))
                    }
                    appUpdater.launchInstaller(state.apkFile)
                } else {
                    appUpdater.openInstallPermissionSettings()
                }
            }
            else -> Unit
        }
    }

    fun openInstallPermissionSettings() {
        appUpdater.openInstallPermissionSettings()
    }

    fun openUpdateInBrowser(url: String) {
        appUpdater.openReleaseInBrowser(url)
    }

    fun refreshInstallPermissionState() {
        val state = _uiState.value.updateState
        if (state is UpdateState.NeedsInstallPermission && appUpdater.canRequestPackageInstalls()) {
            _uiState.update {
                it.copy(updateState = UpdateState.ReadyToInstall(state.release, state.apkFile))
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

    fun connectMock(
        scenario: MockScenario = _uiState.value.mockScenario,
        trigger: String = "mock",
    ) {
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
        startSessionInternal(transport = transport, isMock = true, trigger = trigger)
    }

    fun connectBluetoothDevice(
        device: BluetoothDevice,
        displayName: String,
        trigger: String = "manual",
    ) {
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
            trigger = trigger,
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
        connectBluetoothDevice(match, nameResolver(match), trigger = "auto-connect")
    }

    fun retryConnection() = retryLastConnection()

    fun retryLastConnection() {
        when (val target = lastConnectionTarget) {
            is ConnectionTarget.Mock -> connectMock(target.scenario, trigger = "retry")
            is ConnectionTarget.Bluetooth -> connectBluetoothDevice(target.device, target.displayName, trigger = "retry")
            is ConnectionTarget.Direct -> startSession(transport = target.transport, isMock = target.isMock, trigger = "retry")
            null -> Unit
        }
    }

    fun startSession(
        transport: ObdTransport,
        isMock: Boolean,
        adapterAddress: String? = null,
        onConnected: (() -> Unit)? = null,
        trigger: String = if (isMock) "mock" else "manual",
    ) {
        lastConnectionTarget = ConnectionTarget.Direct(transport, isMock)
        startSessionInternal(
            transport = transport,
            isMock = isMock,
            adapterAddress = adapterAddress,
            trigger = trigger,
            onConnected = onConnected,
        )
    }

    private fun startSessionInternal(
        transport: ObdTransport,
        isMock: Boolean,
        adapterAddress: String? = null,
        trigger: String = if (isMock) "mock" else "manual",
        onConnected: (() -> Unit)? = null,
    ) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch(ioDispatcher) {
            runCatching { activeTransport?.disconnect() }
            activeTransport = transport

            val prevStatus = _uiState.value.connectionStatus
            val settings = _uiState.value.settings
            val addressPart = adapterAddress?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            logInfo(
                "State: $prevStatus -> CONNECTING | trigger=$trigger adapter=${transport.name}$addressPart " +
                    "mode=${if (isMock) "mock" else "bluetooth"} | ${appTelemetry.formatSummary()} | " +
                    formatSettingsSummary(settings),
            )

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

            val sessionValidReadings = mutableMapOf<Wheel, WheelReading>()
            val consecutiveWheelFailures = mutableMapOf<Wheel, Int>()
            var pollCount = 0
            var wheelErrorCount = 0
            var heldGlitchCount = 0
            var loggedFirstReading = false

            try {
                transport.connect()
                val client = Elm327Client(
                    transport = transport,
                    obdHeader = settings.obdHeader,
                    protocolCommand = settings.protocolCommand,
                    clock = clock,
                    onLog = ::appendLog,
                )
                val adapterBanner = client.initialize()
                onConnected?.invoke()
                logInfo("State: CONNECTING -> CONNECTED | adapter=${transport.name} banner=\"$adapterBanner\"")
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = "Connected • $adapterBanner",
                        activeTab = AppTab.DASHBOARD,
                        openedFromMenu = false,
                    )
                }

                // Drain any stale interval-change signal emitted before this session connected.
                pollingIntervalChangedChannel.tryReceive()

                while (isActive) {
                    val freshSnapshot = client.readAllWheels()
                    pollCount++

                    val mergedReadings = linkedMapOf<Wheel, WheelReading>()
                    for (wheel in Focus3TpmsConfig.wheelPids) {
                        val incoming = freshSnapshot[wheel] ?: continue
                        if (incoming.isAvailable) {
                            val previousFailures = consecutiveWheelFailures[wheel] ?: 0
                            if (previousFailures > MAX_TRANSIENT_HOLD_POLLS) {
                                logInfo("Wheel ${wheel.shortName} recovered (${formatBar(incoming.pressureBar)} BAR)")
                            }
                            consecutiveWheelFailures[wheel] = 0
                            sessionValidReadings[wheel] = incoming
                            mergedReadings[wheel] = incoming
                        } else {
                            wheelErrorCount++
                            val failures = (consecutiveWheelFailures[wheel] ?: 0) + 1
                            consecutiveWheelFailures[wheel] = failures
                            val held = sessionValidReadings[wheel]
                            if (held != null && failures <= MAX_TRANSIENT_HOLD_POLLS) {
                                heldGlitchCount++
                                mergedReadings[wheel] = held
                            } else {
                                if (held != null) {
                                    sessionValidReadings.remove(wheel)
                                    logInfo(
                                        "Wheel ${wheel.shortName} unavailable after $failures consecutive failures " +
                                            "(${incoming.error ?: "no data"})",
                                    )
                                }
                                mergedReadings[wheel] = incoming
                            }
                        }
                    }

                    val hasAnyFreshValid = freshSnapshot.readings.values.any { it.isAvailable }
                    if (hasAnyFreshValid && !loggedFirstReading) {
                        loggedFirstReading = true
                        logInfo(
                            "First reading | LF=${formatBar(mergedReadings[Wheel.FRONT_LEFT]?.pressureBar)} " +
                                "RF=${formatBar(mergedReadings[Wheel.FRONT_RIGHT]?.pressureBar)} " +
                                "RR=${formatBar(mergedReadings[Wheel.REAR_RIGHT]?.pressureBar)} " +
                                "LR=${formatBar(mergedReadings[Wheel.REAR_LEFT]?.pressureBar)} BAR",
                        )
                    }

                    _uiState.update { state ->
                        val updatedAtMillis = if (hasAnyFreshValid) {
                            freshSnapshot.updatedAtMillis
                        } else {
                            state.snapshot.updatedAtMillis
                        }
                        state.copy(
                            snapshot = TpmsSnapshot(
                                readings = mergedReadings,
                                updatedAtMillis = updatedAtMillis,
                            ),
                        )
                    }
                    withTimeoutOrNull(_uiState.value.settings.pollingIntervalMillis) {
                        pollingIntervalChangedChannel.receive()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isActive) {
                    throw CancellationException("Session cancelled", e)
                }
                val currentStatus = _uiState.value.connectionStatus
                appendLog(
                    ObdLogEntry(
                        timestampMillis = clock(),
                        direction = ObdLogEntry.Direction.ERROR,
                        payload = e.message ?: "Connection error",
                    ),
                )
                logInfo(
                    "State: $currentStatus -> ERROR | adapter=${transport.name} " +
                        "polls=$pollCount wheelErrors=$wheelErrorCount heldGlitches=$heldGlitchCount",
                )
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.ERROR,
                        activeAdapterName = null,
                        activeAdapterAddress = null,
                        isMockMode = false,
                        statusMessage = e.message ?: "Connection failed",
                    )
                }
                if (activeTransport === transport) {
                    activeTransport = null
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
        val prevStatus = _uiState.value.connectionStatus
        val prevAdapter = _uiState.value.activeAdapterName

        viewModelScope.launch(ioDispatcher) {
            runCatching { transportToClose?.disconnect() }
        }
        val adapterSuffix = prevAdapter?.let { " adapter=$it" }.orEmpty()
        logInfo("State: $prevStatus -> DISCONNECTED | reason=user$adapterSuffix")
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

    suspend fun shutdownForExit() {
        val jobToStop = pollingJob
        pollingJob = null
        jobToStop?.cancel()

        val transportToClose = activeTransport
        activeTransport = null
        val prevStatus = _uiState.value.connectionStatus
        val prevAdapter = _uiState.value.activeAdapterName

        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                activeAdapterName = null,
                activeAdapterAddress = null,
                isMockMode = false,
                statusMessage = "Disconnected",
            )
        }

        withContext(ioDispatcher) {
            runCatching { transportToClose?.disconnect() }
            withTimeoutOrNull(SHUTDOWN_TIMEOUT_MILLIS) {
                jobToStop?.join()
            }
            if (prevStatus != ConnectionStatus.DISCONNECTED) {
                val adapterSuffix = prevAdapter?.let { " adapter=$it" }.orEmpty()
                logInfo("State: $prevStatus -> DISCONNECTED | reason=exit$adapterSuffix")
            }
            logInfo("App exiting")
            logWriteChannel.close()
            withTimeoutOrNull(SHUTDOWN_TIMEOUT_MILLIS) {
                logWriterJob.join()
            }
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    private fun logInfo(message: String) {
        appendLog(
            ObdLogEntry(
                timestampMillis = clock(),
                direction = ObdLogEntry.Direction.INFO,
                payload = message,
            ),
        )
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
        logWriteChannel.trySend(PendingLogWrite(assigned, includeRawTraffic = includeRaw))
    }

    private fun formatSettingsSummary(settings: TpmsSettings): String =
        "unit=${settings.unit.label} textSize=${settings.pressureTextSize.name} " +
            "bg=${settings.dashboardBackground.name} carColor=${settings.carColor.name} " +
            "poll=${settings.pollingIntervalMillis}ms " +
            "header=${settings.obdHeader} proto=${settings.protocolCommand} " +
            "keepScreenOn=${settings.keepScreenOnWhenConnected} autoConnect=${settings.autoConnectLastAdapter} " +
            "debugLog=${settings.debugLoggingEnabled} retention=${settings.logRetentionDays}d " +
            "maskMac=${settings.maskMacOnExport} " +
            "thresholds=${formatBar(settings.thresholds.lowBar)}/" +
            "${formatBar(settings.thresholds.warningLowBar)}/${formatBar(settings.thresholds.highBar)}"

    private fun formatBar(bar: Double?): String =
        if (bar == null) "--" else String.format(Locale.US, "%.2f", bar)

    public override fun onCleared() {
        pollingJob?.cancel()
        pollingJob = null
        val transportToClose = activeTransport
        activeTransport = null
        logWriteChannel.close()
        if (transportToClose != null) {
            CoroutineScope(SupervisorJob() + ioDispatcher).launch {
                runCatching { transportToClose.disconnect() }
            }
        }
        super.onCleared()
    }

    companion object {
        private val MAX_LOG_ENTRIES: Int get() = AppConfig.logging.maxUiEntries
        private val SHUTDOWN_TIMEOUT_MILLIS: Long get() = AppConfig.lifecycle.shutdownTimeoutMillis
        internal val MAX_TRANSIENT_HOLD_POLLS: Int get() = AppConfig.obd.maxTransientHoldPolls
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
