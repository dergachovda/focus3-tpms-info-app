package io.github.dergachovda.focus3tpms.ui

import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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

        viewModel.disconnect()
        advanceTimeBy(100L)
        runCurrent()

        assertEquals(ConnectionStatus.DISCONNECTED, viewModel.uiState.value.connectionStatus)
        assertFalse(viewModel.uiState.value.isMockMode)
    }
}
