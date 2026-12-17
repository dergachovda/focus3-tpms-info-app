package io.github.dergachovda.focus3tpms.obd

import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureStatus
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ClientTest {

    @Test
    fun `initialize sends expected ELM327 sequence and polls all 4 wheels`() = runTest {
        val transport = MockObdTransport(
            wheelPressuresBar = mapOf(
                Wheel.FRONT_LEFT to 2.20,
                Wheel.FRONT_RIGHT to 2.25,
                Wheel.REAR_RIGHT to 1.80, // Low
                Wheel.REAR_LEFT to 2.00,  // Warning
            ),
            responseDelayMillis = 0L,
        )
        val logs = mutableListOf<ObdLogEntry>()
        val client = Elm327Client(
            transport = transport,
            clock = { 1_000L },
            onLog = { logs += it },
        )

        transport.connect()
        val adapterId = client.initialize()
        val snapshot = client.readAllWheels()

        assertTrue(adapterId.contains("ELM327"))
        assertEquals(
            listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATSP0", "ATSH 726", "222813", "222814", "222815", "222816"),
            transport.receivedCommands,
        )

        val thresholds = PressureThresholds(lowBar = 1.9, warningLowBar = 2.1, highBar = 2.8)
        assertEquals(2.20, snapshot[Wheel.FRONT_LEFT]?.pressureBar ?: 0.0, 0.01)
        assertEquals(PressureStatus.NORMAL, snapshot[Wheel.FRONT_LEFT]?.status(thresholds))

        assertEquals(2.25, snapshot[Wheel.FRONT_RIGHT]?.pressureBar ?: 0.0, 0.01)
        assertEquals(PressureStatus.NORMAL, snapshot[Wheel.FRONT_RIGHT]?.status(thresholds))

        assertEquals(1.80, snapshot[Wheel.REAR_RIGHT]?.pressureBar ?: 0.0, 0.01)
        assertEquals(PressureStatus.LOW, snapshot[Wheel.REAR_RIGHT]?.status(thresholds))

        assertEquals(2.00, snapshot[Wheel.REAR_LEFT]?.pressureBar ?: 0.0, 0.01)
        assertEquals(PressureStatus.WARNING, snapshot[Wheel.REAR_LEFT]?.status(thresholds))

        assertTrue(logs.any { it.direction == ObdLogEntry.Direction.TX && it.payload == "ATSH 726" })
        assertTrue(logs.any { it.direction == ObdLogEntry.Direction.RX && it.payload.startsWith("622813") })
    }

    @Test
    fun `sleeping sensor returning NO DATA does not break other wheels`() = runTest {
        val transport = MockObdTransport(
            wheelPressuresBar = mapOf(
                Wheel.FRONT_LEFT to 2.20,
                Wheel.FRONT_RIGHT to null, // Simulates sleeping sensor / NO DATA
                Wheel.REAR_RIGHT to 2.15,
                Wheel.REAR_LEFT to 2.18,
            ),
            responseDelayMillis = 0L,
        )
        val client = Elm327Client(transport = transport, clock = { 2_000L })

        transport.connect()
        client.initialize()
        val snapshot = client.readAllWheels()

        assertTrue(snapshot[Wheel.FRONT_LEFT]!!.isAvailable)
        assertFalse(snapshot[Wheel.FRONT_RIGHT]!!.isAvailable)
        assertNull(snapshot[Wheel.FRONT_RIGHT]!!.pressureBar)
        assertNotNull(snapshot[Wheel.FRONT_RIGHT]!!.error)
        assertEquals(PressureStatus.NO_DATA, snapshot[Wheel.FRONT_RIGHT]!!.status())
        assertTrue(snapshot[Wheel.REAR_RIGHT]!!.isAvailable)
        assertTrue(snapshot[Wheel.REAR_LEFT]!!.isAvailable)
    }
}
