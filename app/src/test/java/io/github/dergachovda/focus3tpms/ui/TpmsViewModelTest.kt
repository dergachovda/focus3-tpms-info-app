package io.github.dergachovda.focus3tpms.ui

import io.github.dergachovda.focus3tpms.data.InMemorySettingsRepository
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.logging.AppTelemetryInfo
import io.github.dergachovda.focus3tpms.logging.LocalLogStore
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdDisconnectedException
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdTransportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class TpmsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `startSession with MockObdTransport populates 4 wheels and disconnects cleanly`() = runTest(testDispatcher) {
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )
        val mockTransport = MockObdTransport(
            wheelPressuresBar = mapOf(
                Wheel.FRONT_LEFT to 2.20,
                Wheel.FRONT_RIGHT to 2.22,
                Wheel.REAR_RIGHT to 2.15,
                Wheel.REAR_LEFT to 2.18,
            ),
            responseDelayMillis = 0L,
            enableDrift = false,
        )

        try {
            viewModel.startSession(transport = mockTransport, isMock = true)
            advanceTimeBy(200L)
            runCurrent()

            val connectedState = viewModel.uiState.value
            assertEquals(ConnectionStatus.CONNECTED, connectedState.connectionStatus)
            assertTrue(connectedState.isMockMode)
            assertEquals(2.20, connectedState.snapshot[Wheel.FRONT_LEFT]?.pressureBar ?: 0.0, 0.01)
            assertEquals(2.15, connectedState.snapshot[Wheel.REAR_RIGHT]?.pressureBar ?: 0.0, 0.01)
            assertTrue(connectedState.logs.isNotEmpty())

            viewModel.setUnit(PressureUnit.PSI)
            assertEquals(PressureUnit.PSI, viewModel.uiState.value.settings.unit)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }

        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertFalse(viewModel.uiState.value.isMockMode)
    }

    @Test
    fun `settings load from repository, persist mutations, and resetDefaults restores defaults`() = runTest(testDispatcher) {
        val initial = TpmsSettings(
            unit = PressureUnit.PSI,
            thresholds = PressureThresholds(lowBar = 1.8, warningLowBar = 2.0, highBar = 2.9),
            pollingIntervalMillis = 3_000L,
            obdHeader = "7E0",
            protocolCommand = "ATSP6",
        )
        val repository = InMemorySettingsRepository(initial)
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            settingsRepository = repository,
        )

        assertEquals(initial, viewModel.uiState.value.settings)

        viewModel.setUnit(PressureUnit.KPA)
        viewModel.setPressureTextSize(PressureTextSize.EXTRA_LARGE)
        viewModel.setDashboardBackground(DashboardBackgroundStyle.PURE_BLACK)
        viewModel.setCarColor(CarSilhouetteColor.RACE_RED)
        viewModel.setPollingInterval(5_000L)
        viewModel.updateThresholds(lowBar = 1.7, warningLowBar = 2.05, highBar = 3.0)
        viewModel.updateObdConfig(" 726 ", " atsp0 ")

        val saved = repository.load()
        assertEquals(PressureUnit.KPA, saved.unit)
        assertEquals(PressureTextSize.EXTRA_LARGE, saved.pressureTextSize)
        assertEquals(DashboardBackgroundStyle.PURE_BLACK, saved.dashboardBackground)
        assertEquals(CarSilhouetteColor.RACE_RED, saved.carColor)
        assertEquals(5_000L, saved.pollingIntervalMillis)
        assertEquals(1.7, saved.thresholds.lowBar, 0.0001)
        assertEquals(2.05, saved.thresholds.warningLowBar, 0.0001)
        assertEquals(3.0, saved.thresholds.highBar, 0.0001)
        assertEquals("726", saved.obdHeader)
        assertEquals("ATSP0", saved.protocolCommand)

        // Invalid thresholds must be ignored
        viewModel.updateThresholds(lowBar = 2.5, warningLowBar = 2.0, highBar = 2.8)
        assertEquals(1.7, repository.load().thresholds.lowBar, 0.0001)

        viewModel.resetDefaults()
        val defaults = TpmsSettings(
            unit = PressureUnit.BAR,
            thresholds = PressureThresholds(),
            pollingIntervalMillis = 3_000L,
            obdHeader = Focus3TpmsConfig.OBD_HEADER,
            protocolCommand = Elm327Client.DEFAULT_PROTOCOL_COMMAND,
        )
        assertEquals(defaults, viewModel.uiState.value.settings)
        assertEquals(defaults, repository.load())
    }

    @Test
    fun `applySettings persists batch edits and exitSettingsToDashboard returns to dashboard`() = runTest(testDispatcher) {
        val repository = InMemorySettingsRepository()
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            settingsRepository = repository,
        )

        viewModel.selectTab(AppTab.SETTINGS, fromMenu = true)
        assertEquals(AppTab.SETTINGS, viewModel.uiState.value.activeTab)

        val updated = TpmsSettings(
            unit = PressureUnit.PSI,
            pressureTextSize = PressureTextSize.LARGE,
            dashboardBackground = DashboardBackgroundStyle.RED_GLOW,
            carColor = CarSilhouetteColor.DEEP_IMPACT_BLUE,
            pollingIntervalMillis = 10_000L,
            obdHeader = " 726 ",
            protocolCommand = " atsp6 ",
        )
        viewModel.applySettings(updated, reconnectIfObdChanged = false)

        val saved = repository.load()
        assertEquals(PressureUnit.PSI, saved.unit)
        assertEquals(PressureTextSize.LARGE, saved.pressureTextSize)
        assertEquals(DashboardBackgroundStyle.RED_GLOW, saved.dashboardBackground)
        assertEquals(CarSilhouetteColor.DEEP_IMPACT_BLUE, saved.carColor)
        assertEquals(10_000L, saved.pollingIntervalMillis)
        assertEquals("726", saved.obdHeader)
        assertEquals("ATSP6", saved.protocolCommand)
        // Apply keeps user in Settings
        assertEquals(AppTab.SETTINGS, viewModel.uiState.value.activeTab)

        // Save-and-exit returns to main dashboard without reopening menu
        viewModel.exitSettingsToDashboard()
        assertEquals(AppTab.DASHBOARD, viewModel.uiState.value.activeTab)
        assertFalse(viewModel.uiState.value.openedFromMenu)
    }

    @Test
    fun `saveObdConfigAndReconnect updates settings and reconnects active mock session`() = runTest(testDispatcher) {
        val repository = InMemorySettingsRepository()
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
            settingsRepository = repository,
        )

        try {
            viewModel.connectMock(MockScenario.NORMAL)
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

            viewModel.saveObdConfigAndReconnect(header = "726", protocolCommand = "ATSP6")
            advanceTimeBy(1_000L)
            runCurrent()

            assertEquals("ATSP6", repository.load().protocolCommand)
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertTrue(viewModel.uiState.value.isMockMode)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `obd log entry ids increment monotonically past 200-entry rolling cap`() = runTest(testDispatcher) {
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )
        val mockTransport = MockObdTransport(
            responseDelayMillis = 0L,
            enableDrift = false,
        )

        try {
            viewModel.startSession(transport = mockTransport, isMock = true)
            advanceTimeBy(90_000L)
            runCurrent()

            val logs = viewModel.uiState.value.logs
            assertEquals(200, logs.size)
            assertTrue("Expected oldest retained log id > 1 after rolling eviction", logs.first().id > 1L)
            assertTrue("Expected newest log id > 200", logs.last().id > 200L)
            logs.zipWithNext { prev, next ->
                assertTrue("Expected strictly increasing log ids: ${prev.id} -> ${next.id}", next.id > prev.id)
            }
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `keepScreenOnWhenConnected loads, toggles, persists, and resets to default`() = runTest(testDispatcher) {
        val repository = InMemorySettingsRepository(
            TpmsSettings(keepScreenOnWhenConnected = false),
        )
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            settingsRepository = repository,
        )

        assertFalse(viewModel.uiState.value.settings.keepScreenOnWhenConnected)

        viewModel.setKeepScreenOnWhenConnected(true)
        assertTrue(viewModel.uiState.value.settings.keepScreenOnWhenConnected)
        assertTrue(repository.load().keepScreenOnWhenConnected)

        viewModel.setKeepScreenOnWhenConnected(false)
        assertFalse(repository.load().keepScreenOnWhenConnected)

        viewModel.resetDefaults()
        assertTrue(viewModel.uiState.value.settings.keepScreenOnWhenConnected)
        assertTrue(repository.load().keepScreenOnWhenConnected)
    }

    @Test
    fun `retryLastConnection preserves error statusMessage and reconnects on retry`() = runTest(testDispatcher) {
        val delegate = MockObdTransport(
            responseDelayMillis = 0L,
            enableDrift = false,
        )
        var shouldFail = true
        val flakyTransport = object : ObdTransport {
            override val name: String = "vLinker FD+"
            override val isConnected: Boolean
                get() = delegate.isConnected

            override suspend fun connect() {
                if (shouldFail) {
                    throw ObdTransportException("RFCOMM socket timeout")
                }
                delegate.connect()
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
                delegate.sendCommand(command, timeoutMillis)

            override suspend fun disconnect() {
                delegate.disconnect()
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )

        try {
            assertFalse(viewModel.uiState.value.canRetry)

            viewModel.startSession(transport = flakyTransport, isMock = false)
            runCurrent()

            val errorState = viewModel.uiState.value
            assertEquals(ConnectionStatus.ERROR, errorState.connectionStatus)
            assertEquals("RFCOMM socket timeout", errorState.statusMessage)
            assertTrue(errorState.canRetry)
            assertEquals("vLinker FD+", errorState.lastAdapterName)

            shouldFail = false
            viewModel.retryLastConnection()
            advanceTimeBy(200L)
            runCurrent()

            val connectedState = viewModel.uiState.value
            assertEquals(ConnectionStatus.CONNECTED, connectedState.connectionStatus)
            assertTrue(connectedState.canRetry)
            assertEquals("vLinker FD+", connectedState.activeAdapterName)
            assertEquals(2.20, connectedState.snapshot[Wheel.FRONT_LEFT]?.pressureBar ?: 0.0, 0.05)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }

        val disconnectedState = viewModel.uiState.value
        assertEquals(ConnectionStatus.DISCONNECTED, disconnectedState.connectionStatus)
        assertTrue(disconnectedState.canRetry)
        assertEquals("vLinker FD+", disconnectedState.lastAdapterName)
    }

    @Test
    fun `retryLastConnection reconnects last mock scenario after disconnect`() = runTest(testDispatcher) {
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )

        try {
            viewModel.connectMock(MockScenario.LOW_REAR_RIGHT)
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)

            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
            assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
            assertTrue(viewModel.uiState.value.canRetry)

            viewModel.retryLastConnection()
            advanceTimeBy(1_000L)
            runCurrent()

            val reconnected = viewModel.uiState.value
            assertEquals(ConnectionStatus.CONNECTED, reconnected.connectionStatus)
            assertTrue(reconnected.isMockMode)
            assertEquals(MockScenario.LOW_REAR_RIGHT, reconnected.mockScenario)
            assertEquals(1.75, reconnected.snapshot[Wheel.REAR_RIGHT]?.pressureBar ?: 0.0, 0.05)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `TpmsSnapshot isStale respects dynamic polling threshold`() {
        val snapshot = TpmsSnapshot.empty(nowMillis = 10_000L)

        val defaultThreshold = maxOf(15_000L, 2_000L * 3)
        assertEquals(15_000L, defaultThreshold)
        assertFalse(snapshot.isStale(nowMillis = 25_000L, staleAfterMillis = defaultThreshold))
        assertTrue(snapshot.isStale(nowMillis = 25_001L, staleAfterMillis = defaultThreshold))

        val slowPollingThreshold = maxOf(15_000L, 10_000L * 3)
        assertEquals(30_000L, slowPollingThreshold)
        assertFalse(snapshot.isStale(nowMillis = 40_000L, staleAfterMillis = slowPollingThreshold))
        assertTrue(snapshot.isStale(nowMillis = 40_001L, staleAfterMillis = slowPollingThreshold))
    }

    @Test
    fun `autoConnectLastAdapter loads, toggles, persists, and resets to default`() = runTest(testDispatcher) {
        val repository = InMemorySettingsRepository(
            TpmsSettings(
                lastAdapterAddress = "AA:BB:CC:DD:EE:FF",
                lastAdapterName = "vLinker FD+",
                autoConnectLastAdapter = true,
            ),
        )
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            settingsRepository = repository,
        )

        assertTrue(viewModel.uiState.value.settings.autoConnectLastAdapter)
        assertEquals("AA:BB:CC:DD:EE:FF", viewModel.uiState.value.settings.lastAdapterAddress)
        assertEquals("vLinker FD+", viewModel.uiState.value.settings.lastAdapterName)

        viewModel.setAutoConnectLastAdapter(false)
        assertFalse(viewModel.uiState.value.settings.autoConnectLastAdapter)
        assertFalse(repository.load().autoConnectLastAdapter)

        viewModel.setAutoConnectLastAdapter(true)
        assertTrue(repository.load().autoConnectLastAdapter)

        viewModel.resetDefaults()
        assertFalse(viewModel.uiState.value.settings.autoConnectLastAdapter)
        assertNull(viewModel.uiState.value.settings.lastAdapterAddress)
        assertNull(viewModel.uiState.value.settings.lastAdapterName)
        assertFalse(repository.load().autoConnectLastAdapter)
    }

    @Test
    fun `sortPairedAdapters puts remembered adapter first, then likely OBD adapters, then alphabetical`() {
        val devices = listOf(
            PairedDeviceUi("Sony WH-1000XM5", "11:22:33:44:55:01"),
            PairedDeviceUi("Vgate vLinker FD+", "11:22:33:44:55:02"),
            PairedDeviceUi("Anker Soundcore", "11:22:33:44:55:03"),
            PairedDeviceUi("ELM327 v1.5", "11:22:33:44:55:04"),
            PairedDeviceUi("OBDII", "11:22:33:44:55:05"),
            PairedDeviceUi("Carista", "11:22:33:44:55:06"),
        )

        val sorted = sortPairedAdapters(devices, lastAdapterAddress = "11:22:33:44:55:01")

        assertEquals(
            listOf(
                "Sony WH-1000XM5",
                "Carista",
                "ELM327 v1.5",
                "OBDII",
                "Vgate vLinker FD+",
                "Anker Soundcore",
            ),
            sorted.map { it.name },
        )
    }

    @Test
    fun `isLikelyObdAdapter and findMatchingAdapter handle keywords and case-insensitive addresses`() {
        assertTrue(isLikelyObdAdapter("Vgate vLinker FD+"))
        assertTrue(isLikelyObdAdapter("KONNWEI KW902"))
        assertTrue(isLikelyObdAdapter("Viecar Bluetooth 4.0"))
        assertTrue(isLikelyObdAdapter("OBDLink MX+"))
        assertFalse(isLikelyObdAdapter("Ford Audio"))

        val devices = listOf(
            PairedDeviceUi("vLinker FD+", "aa:bb:cc:dd:ee:ff"),
            PairedDeviceUi("Ford Audio", "11:22:33:44:55:66"),
        )
        assertEquals("aa:bb:cc:dd:ee:ff", findMatchingAdapter(devices, "AA:BB:CC:DD:EE:FF")?.address)
        assertNull(findMatchingAdapter(devices, "00:00:00:00:00:00"))
        assertNull(findMatchingAdapter(devices, null))
    }

    @Test
    fun `startSession invokes onConnected and retryConnection reconnects mock session`() = runTest(testDispatcher) {
        val repository = InMemorySettingsRepository()
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
            settingsRepository = repository,
        )
        val mockTransport = MockObdTransport(
            responseDelayMillis = 0L,
            enableDrift = false,
        )
        var onConnectedCalls = 0

        try {
            viewModel.startSession(
                transport = mockTransport,
                isMock = true,
                adapterAddress = "00:11:22:33:44:55",
                onConnected = { onConnectedCalls++ },
            )
            runCurrent()

            assertEquals(1, onConnectedCalls)
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertEquals("00:11:22:33:44:55", viewModel.uiState.value.activeAdapterAddress)

            viewModel.retryConnection()
            advanceTimeBy(1_000L)
            runCurrent()
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }

        assertNull(viewModel.uiState.value.activeAdapterAddress)
    }

    @Test
    fun `diagnostic logging settings, prune, clear, and export integrate with LocalLogStore`() = runTest(testDispatcher) {
        val fakeStore = object : LocalLogStore {
            val written = mutableListOf<Pair<ObdLogEntry, Boolean>>()
            val prunedDays = mutableListOf<Int>()
            var clearedCount = 0
            var lastMaskArg: Boolean? = null

            override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) {
                written += entry to includeRawTraffic
            }

            override fun pruneExpired(retentionDays: Int) {
                prunedDays += retentionDays
            }

            override fun stats(): LogStoreStats =
                LogStoreStats(fileCount = if (written.isEmpty()) 0 else 1, totalBytes = written.size * 64L)

            override fun clear() {
                clearedCount++
                written.clear()
            }

            override fun exportZip(maskMacAddresses: Boolean): File? {
                lastMaskArg = maskMacAddresses
                return if (written.isEmpty()) null else File("dummy.zip")
            }
        }
        val repository = InMemorySettingsRepository()
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
            settingsRepository = repository,
            localLogStore = fakeStore,
        )

        runCurrent()
        assertEquals(listOf(7), fakeStore.prunedDays)

        viewModel.setDebugLoggingEnabled(true)
        viewModel.setLogRetentionDays(30)
        viewModel.setMaskMacOnExport(false)
        runCurrent()

        assertTrue(repository.load().debugLoggingEnabled)
        assertEquals(30, repository.load().logRetentionDays)
        assertFalse(repository.load().maskMacOnExport)
        assertEquals(listOf(7, 30), fakeStore.prunedDays)

        val mockTransport = MockObdTransport(responseDelayMillis = 0L, enableDrift = false)
        try {
            viewModel.startSession(transport = mockTransport, isMock = true)
            advanceTimeBy(200L)
            runCurrent()
            val sessionWrites = fakeStore.written.dropWhile { (_, includeRaw) -> !includeRaw }
            assertTrue(sessionWrites.isNotEmpty())
            assertTrue(sessionWrites.all { (_, includeRaw) -> includeRaw })
            assertTrue(sessionWrites.any { (entry, _) -> entry.direction == ObdLogEntry.Direction.TX })
            assertEquals(1, viewModel.uiState.value.logStoreStats.fileCount)

            val exported = viewModel.exportLogsZip()
            assertEquals(File("dummy.zip"), exported)
            assertEquals(false, fakeStore.lastMaskArg)

            viewModel.clearStoredLogs()
            runCurrent()
            assertEquals(1, fakeStore.clearedCount)
            assertEquals(0, viewModel.uiState.value.logStoreStats.fileCount)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `transient wheel failure holds previous reading for 2 polls then clears and recovers`() = runTest(testDispatcher) {
        var nowMillis = 10_000L
        var pollIndex = 0
        val transport = object : ObdTransport {
            override val name: String = "Glitchy ELM"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                if (command == "ATZ") return "ELM327 v1.5"
                if (command.startsWith("AT")) return "OK"
                if (command == "222813") pollIndex++
                val rfFails = pollIndex in 2..4
                return when (command) {
                    "222813" -> "6228130278"
                    "222814" -> if (rfFails) "CAN ERROR" else "6228140273"
                    "222815" -> "62281502A0"
                    "222816" -> "6228160282"
                    else -> "NO DATA"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { nowMillis },
        )

        try {
            viewModel.startSession(transport = transport, isMock = false)
            advanceTimeBy(200L)
            runCurrent()

            val initialRf = viewModel.uiState.value.snapshot[Wheel.FRONT_RIGHT]!!
            assertTrue(initialRf.isAvailable)
            val initialTimestamp = initialRf.timestampMillis

            // Poll 2 (1st consecutive RF failure): held with original timestamp
            nowMillis += 3_000L
            advanceTimeBy(3_300L)
            runCurrent()
            val held1 = viewModel.uiState.value.snapshot[Wheel.FRONT_RIGHT]!!
            assertTrue(held1.isAvailable)
            assertEquals(initialTimestamp, held1.timestampMillis)

            // Poll 3 (2nd consecutive RF failure): still held
            nowMillis += 3_000L
            advanceTimeBy(3_300L)
            runCurrent()
            val held2 = viewModel.uiState.value.snapshot[Wheel.FRONT_RIGHT]!!
            assertTrue(held2.isAvailable)
            assertEquals(initialTimestamp, held2.timestampMillis)

            // Poll 4 (3rd consecutive RF failure): exceeds MAX_TRANSIENT_HOLD_POLLS -> NO_DATA / error
            nowMillis += 3_000L
            advanceTimeBy(3_300L)
            runCurrent()
            val expired = viewModel.uiState.value.snapshot[Wheel.FRONT_RIGHT]!!
            assertFalse(expired.isAvailable)
            assertEquals("CAN ERROR", expired.error)

            // Poll 5: recovers cleanly
            nowMillis += 3_000L
            advanceTimeBy(3_300L)
            runCurrent()
            val recovered = viewModel.uiState.value.snapshot[Wheel.FRONT_RIGHT]!!
            assertTrue(recovered.isAvailable)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `when all 4 wheels fail snapshot updatedAtMillis does not advance`() = runTest(testDispatcher) {
        var nowMillis = 20_000L
        var pollIndex = 0
        val transport = object : ObdTransport {
            override val name: String = "AllFail ELM"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                if (command == "ATZ") return "ELM327 v1.5"
                if (command.startsWith("AT")) return "OK"
                if (command == "222813") pollIndex++
                return if (pollIndex == 1) {
                    when (command) {
                        "222813" -> "6228130278"
                        "222814" -> "6228140273"
                        "222815" -> "62281502A0"
                        "222816" -> "6228160282"
                        else -> "NO DATA"
                    }
                } else {
                    "NO DATA"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { nowMillis },
        )

        try {
            viewModel.startSession(transport = transport, isMock = false)
            advanceTimeBy(200L)
            runCurrent()
            val firstUpdatedAt = viewModel.uiState.value.snapshot.updatedAtMillis
            assertEquals(20_000L, firstUpdatedAt)

            nowMillis = 30_000L
            advanceTimeBy(3_300L)
            runCurrent()
            assertEquals(firstUpdatedAt, viewModel.uiState.value.snapshot.updatedAtMillis)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `mid-session ObdDisconnectedException stops polling transitions to ERROR and preserves snapshot for retry`() = runTest(testDispatcher) {
        var failAfterPoll1 = true
        var pollCallsAfterDisconnect = 0
        var disconnectCount = 0
        var isPowerCut = false

        val transport = object : ObdTransport {
            override val name: String = "OBDII"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
                isPowerCut = false
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                if (isPowerCut) {
                    pollCallsAfterDisconnect++
                    throw ObdDisconnectedException("Broken pipe")
                }
                if (command == "ATZ") return "ELM327 v1.5"
                if (command.startsWith("AT")) return "OK"
                if (failAfterPoll1 && command == "222813" && pollCallsAfterDisconnect == 0) {
                    // First poll succeeds; power is cut before second poll
                }
                return when (command) {
                    "222813" -> "6228130278"
                    "222814" -> "6228140273"
                    "222815" -> "62281502A0"
                    "222816" -> {
                        if (failAfterPoll1) isPowerCut = true
                        "6228160282"
                    }
                    else -> "NO DATA"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
                disconnectCount++
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 30_000L },
        )

        try {
            viewModel.startSession(transport = transport, isMock = false)
            advanceTimeBy(200L)
            runCurrent()

            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
            assertTrue(viewModel.uiState.value.snapshot[Wheel.FRONT_LEFT]!!.isAvailable)

            // Next poll hits ObdDisconnectedException -> immediately stops polling and enters ERROR
            advanceTimeBy(3_300L)
            runCurrent()

            val errorState = viewModel.uiState.value
            assertEquals(ConnectionStatus.ERROR, errorState.connectionStatus)
            assertNull(errorState.activeAdapterName)
            assertTrue(errorState.canRetry)
            assertTrue(errorState.snapshot[Wheel.FRONT_LEFT]!!.isAvailable)
            assertTrue(disconnectCount >= 1)
            assertEquals(1, errorState.logs.count { it.direction == ObdLogEntry.Direction.ERROR })

            // Advance further time; no additional poll calls should happen on the dead socket
            val callsAtError = pollCallsAfterDisconnect
            advanceTimeBy(10_000L)
            runCurrent()
            assertEquals(callsAtError, pollCallsAfterDisconnect)

            // Retry reconnects cleanly
            failAfterPoll1 = false
            viewModel.retryLastConnection()
            advanceTimeBy(200L)
            runCurrent()
            assertEquals(ConnectionStatus.CONNECTED, viewModel.uiState.value.connectionStatus)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `startup telemetry settings changes lifecycle transitions and FIFO log ordering are recorded`() = runTest(testDispatcher) {
        val writtenOrder = mutableListOf<ObdLogEntry>()
        val spyStore = object : LocalLogStore {
            override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) {
                writtenOrder += entry
            }

            override fun pruneExpired(retentionDays: Int) = Unit
            override fun stats(): LogStoreStats = LogStoreStats(fileCount = 1, totalBytes = writtenOrder.size * 32L)
            override fun clear() {
                writtenOrder.clear()
            }

            override fun exportZip(maskMacAddresses: Boolean): File? = null
        }

        val telemetry = AppTelemetryInfo(
            appVersionName = "0.1.0dev4",
            appVersionCode = 4,
            buildType = "debug",
            androidRelease = "15",
            sdkInt = 35,
            deviceModel = "Google Pixel 8",
        )
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 1_000L },
            localLogStore = spyStore,
            appTelemetry = telemetry,
        )
        runCurrent()

        assertTrue(writtenOrder.any { it.payload.contains("App started | app=0.1.0dev4 (4/debug) android=15 (API 35) device=Google Pixel 8") })
        assertTrue(writtenOrder.any { it.payload.contains("Settings loaded | unit=BAR") })

        viewModel.setPollingInterval(5_000L)
        val mockTransport = MockObdTransport(responseDelayMillis = 0L, enableDrift = false)
        try {
            viewModel.startSession(transport = mockTransport, isMock = true)
            advanceTimeBy(200L)
            runCurrent()
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }

        assertTrue(writtenOrder.any { it.payload.contains("Setting changed | poll=5000ms") })
        assertTrue(writtenOrder.any { it.payload.contains("State: DISCONNECTED -> CONNECTING") })
        assertTrue(writtenOrder.any { it.payload.contains("State: CONNECTING -> CONNECTED") })
        assertTrue(writtenOrder.any { it.payload.contains("First reading | LF=") })
        assertTrue(writtenOrder.any { it.payload.contains("State: CONNECTED -> DISCONNECTED | reason=user") })

        writtenOrder.zipWithNext { prev, next ->
            assertTrue("Expected strictly increasing FIFO ids: ${prev.id} -> ${next.id}", next.id > prev.id)
        }
    }

    @Test
    fun `startSession strips echoed ATZ from statusMessage and CONNECTED banner log`() = runTest(testDispatcher) {
        val transport = object : ObdTransport {
            override val name: String = "vLinker FD+"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
                when (command) {
                    "ATZ" -> "ATZ   ELM327 v1.5"
                    "222813" -> "6228130278"
                    "222814" -> "6228140273"
                    "222815" -> "62281502A0"
                    "222816" -> "6228160282"
                    else -> "OK"
                }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )

        try {
            viewModel.startSession(transport = transport, isMock = false)
            advanceTimeBy(200L)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(ConnectionStatus.CONNECTED, state.connectionStatus)
            assertEquals("Connected • ELM327 v1.5", state.statusMessage)
            assertTrue(
                state.logs.any {
                    it.direction == ObdLogEntry.Direction.INFO &&
                        it.payload == "State: CONNECTING -> CONNECTED | adapter=vLinker FD+ banner=\"ELM327 v1.5\""
                },
            )
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `onAppForegrounded and onAppBackgrounded persist INFO lifecycle logs even when debug mode is off`() = runTest(testDispatcher) {
        val written = mutableListOf<Pair<ObdLogEntry, Boolean>>()
        val spyStore = object : LocalLogStore {
            override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) {
                written += entry to includeRawTraffic
            }

            override fun pruneExpired(retentionDays: Int) = Unit
            override fun stats(): LogStoreStats = LogStoreStats()
            override fun clear() = Unit
            override fun exportZip(maskMacAddresses: Boolean): File? = null
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 1_000L },
            localLogStore = spyStore,
        )
        runCurrent()

        assertFalse(viewModel.uiState.value.settings.debugLoggingEnabled)
        viewModel.onAppBackgrounded()
        viewModel.onAppForegrounded()
        runCurrent()

        assertTrue(written.any { (e, raw) -> !raw && e.direction == ObdLogEntry.Direction.INFO && e.payload.contains("App backgrounded | status=DISCONNECTED") })
        assertTrue(written.any { (e, raw) -> !raw && e.direction == ObdLogEntry.Direction.INFO && e.payload.contains("App foregrounded | status=DISCONNECTED") })
    }

    @Test
    fun `polling interval clamps legacy 1s and 2s up to 3s, allows 30s, and wakes active sleep immediately`() = runTest(testDispatcher) {
        assertEquals(3_000L, TpmsSettings.clampPollingInterval(1_000L))
        assertEquals(3_000L, TpmsSettings.clampPollingInterval(2_000L))
        assertEquals(30_000L, TpmsSettings.clampPollingInterval(30_000L))
        assertEquals(30_000L, TpmsSettings.clampPollingInterval(60_000L))

        val repository = InMemorySettingsRepository(
            TpmsSettings(pollingIntervalMillis = 30_000L),
        )
        var pollCount = 0
        val transport = object : ObdTransport {
            override val name: String = "Polling Spy"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                if (command == "ATZ") return "ELM327 v1.5"
                if (command.startsWith("AT")) return "OK"
                if (command == "222813") pollCount++
                return when (command) {
                    "222813" -> "6228130278"
                    "222814" -> "6228140273"
                    "222815" -> "62281502A0"
                    "222816" -> "6228160282"
                    else -> "OK"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
            settingsRepository = repository,
        )

        viewModel.setPollingInterval(1_000L)
        assertEquals(3_000L, viewModel.uiState.value.settings.pollingIntervalMillis)
        assertEquals(3_000L, repository.load().pollingIntervalMillis)

        viewModel.setPollingInterval(30_000L)
        assertEquals(30_000L, viewModel.uiState.value.settings.pollingIntervalMillis)

        try {
            viewModel.startSession(transport = transport, isMock = false)
            advanceTimeBy(200L)
            runCurrent()
            assertEquals(1, pollCount)

            // Advance 2s into the 30s sleep, then switch to 3s -> should wake immediately for poll 2
            advanceTimeBy(2_000L)
            runCurrent()
            assertEquals(1, pollCount)

            viewModel.setPollingInterval(3_000L)
            advanceTimeBy(200L)
            runCurrent()
            assertEquals(2, pollCount)
        } finally {
            viewModel.disconnect()
            advanceTimeBy(100L)
            runCurrent()
        }
    }

    @Test
    fun `navigateBackToDashboard returns true only when opened from navigation menu`() = runTest(testDispatcher) {
        val viewModel = TpmsViewModel(ioDispatcher = testDispatcher)

        viewModel.selectTab(AppTab.SETTINGS, fromMenu = true)
        assertEquals(AppTab.SETTINGS, viewModel.uiState.value.activeTab)
        assertTrue(viewModel.uiState.value.openedFromMenu)
        assertTrue(viewModel.navigateBackToDashboard())
        assertEquals(AppTab.DASHBOARD, viewModel.uiState.value.activeTab)
        assertFalse(viewModel.uiState.value.openedFromMenu)

        viewModel.selectTab(AppTab.ADAPTER, fromMenu = false)
        assertEquals(AppTab.ADAPTER, viewModel.uiState.value.activeTab)
        assertFalse(viewModel.uiState.value.openedFromMenu)
        assertFalse(viewModel.navigateBackToDashboard())
        assertEquals(AppTab.DASHBOARD, viewModel.uiState.value.activeTab)
    }

    @Test
    fun `shutdownForExit disconnects transport flushes exit logs and emits no spurious ERROR`() = runTest(testDispatcher) {
        val written = mutableListOf<ObdLogEntry>()
        val spyStore = object : LocalLogStore {
            override fun write(entry: ObdLogEntry, includeRawTraffic: Boolean) {
                written += entry
            }

            override fun pruneExpired(retentionDays: Int) = Unit
            override fun stats(): LogStoreStats = LogStoreStats(fileCount = 1, totalBytes = 64L)
            override fun clear() = Unit
            override fun exportZip(maskMacAddresses: Boolean): File? = null
        }

        val mockTransport = MockObdTransport(responseDelayMillis = 0L, enableDrift = false)
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
            localLogStore = spyStore,
        )

        viewModel.startSession(transport = mockTransport, isMock = true)
        advanceTimeBy(200L)
        runCurrent()
        assertTrue(mockTransport.isConnected)

        viewModel.shutdownForExit()

        assertFalse(mockTransport.isConnected)
        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertNull(viewModel.uiState.value.activeAdapterName)
        assertTrue(written.any { it.payload.contains("State: CONNECTED -> DISCONNECTED | reason=exit") })
        assertTrue(written.any { it.payload == "App exiting" })
        assertTrue(written.none { it.direction == ObdLogEntry.Direction.ERROR })
    }

    @Test
    fun `onCleared disconnects active transport when destroyed without shutdownForExit`() = runTest(testDispatcher) {
        val mockTransport = MockObdTransport(responseDelayMillis = 0L, enableDrift = false)
        val viewModel = TpmsViewModel(
            ioDispatcher = testDispatcher,
            clock = { 10_000L },
        )

        viewModel.startSession(transport = mockTransport, isMock = true)
        advanceTimeBy(200L)
        runCurrent()
        assertTrue(mockTransport.isConnected)

        viewModel.onCleared()
        advanceTimeBy(100L)
        runCurrent()

        assertFalse(mockTransport.isConnected)
    }
}
