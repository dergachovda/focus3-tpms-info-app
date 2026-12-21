package io.github.dergachovda.focus3tpms.ui

import io.github.dergachovda.focus3tpms.data.InMemorySettingsRepository
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.logging.LocalLogStore
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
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
        viewModel.setPollingInterval(5_000L)
        viewModel.updateThresholds(lowBar = 1.7, warningLowBar = 2.05, highBar = 3.0)
        viewModel.updateObdConfig(" 726 ", " atsp0 ")

        val saved = repository.load()
        assertEquals(PressureUnit.KPA, saved.unit)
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
            pollingIntervalMillis = 2_000L,
            obdHeader = Focus3TpmsConfig.OBD_HEADER,
            protocolCommand = Elm327Client.DEFAULT_PROTOCOL_COMMAND,
        )
        assertEquals(defaults, viewModel.uiState.value.settings)
        assertEquals(defaults, repository.load())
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
            advanceTimeBy(60_000L)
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
            runCurrent()
            assertTrue(fakeStore.written.isNotEmpty())
            assertTrue(fakeStore.written.all { (_, includeRaw) -> includeRaw })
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
}
