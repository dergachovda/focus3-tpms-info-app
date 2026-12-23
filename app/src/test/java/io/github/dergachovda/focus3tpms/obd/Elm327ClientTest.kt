package io.github.dergachovda.focus3tpms.obd

import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureStatus
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.transport.MockObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdDisconnectedException
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    @Test
    fun `readAllWheels retries once on transient CAN ERROR and does not retry NO DATA`() = runTest {
        val sentCommands = mutableListOf<String>()
        var rfAttempts = 0
        var lrAttempts = 0
        val transport = object : ObdTransport {
            override val name: String = "Flaky CAN"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                sentCommands += command
                return when (command) {
                    "ATZ" -> "ELM327 v1.5"
                    "222813" -> "6228130278"
                    "222814" -> {
                        rfAttempts++
                        if (rfAttempts == 1) "CAN ERROR" else "6228140273"
                    }
                    "222815" -> "62281502A0"
                    "222816" -> {
                        lrAttempts++
                        "NO DATA"
                    }
                    else -> "OK"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val client = Elm327Client(
            transport = transport,
            clock = { 3_000L },
            interCommandDelayMillis = 0L,
            transientErrorRetryDelayMillis = 0L,
        )
        transport.connect()
        client.initialize()
        val snapshot = client.readAllWheels()

        assertEquals(2, rfAttempts)
        assertEquals(1, lrAttempts)
        assertTrue(snapshot[Wheel.FRONT_RIGHT]!!.isAvailable)
        assertFalse(snapshot[Wheel.REAR_LEFT]!!.isAvailable)
        assertEquals("NO DATA", snapshot[Wheel.REAR_LEFT]!!.error)
        assertEquals(
            listOf("222813", "222814", "222814", "222815", "222816"),
            sentCommands.drop(6),
        )
    }

    @Test
    fun `readAllWheels propagates ObdDisconnectedException immediately without polling remaining wheels`() = runTest {
        val sentCommands = mutableListOf<String>()
        val transport = object : ObdTransport {
            override val name: String = "Dropping BT"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                sentCommands += command
                return when (command) {
                    "ATZ" -> "ELM327 v1.5"
                    "222813" -> "6228130278"
                    "222814" -> throw ObdDisconnectedException("Bluetooth stream closed")
                    else -> "OK"
                }
            }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val logs = mutableListOf<ObdLogEntry>()
        val client = Elm327Client(
            transport = transport,
            interCommandDelayMillis = 0L,
            onLog = { logs += it },
        )
        transport.connect()
        client.initialize()

        var caught: ObdDisconnectedException? = null
        try {
            client.readAllWheels()
        } catch (e: ObdDisconnectedException) {
            caught = e
        }

        assertNotNull(caught)
        assertEquals(listOf("222813", "222814"), sentCommands.drop(6))
        assertTrue(logs.none { it.direction == ObdLogEntry.Direction.ERROR })
    }

    @Test
    fun `first OBD query uses extended timeout and subsequent queries use default timeout`() = runTest {
        val recordedTimeouts = mutableListOf<Pair<String, Long>>()
        val transport = object : ObdTransport {
            override val name: String = "Timeout Spy"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
                recordedTimeouts += command to timeoutMillis
                return when (command) {
                    "ATZ" -> "ELM327 v1.5"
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

        val client = Elm327Client(transport = transport, interCommandDelayMillis = 0L)
        transport.connect()
        client.initialize()
        client.readAllWheels()

        val obdTimeouts = recordedTimeouts.drop(6)
        assertEquals("222813" to Elm327Client.FIRST_OBD_COMMAND_TIMEOUT_MILLIS, obdTimeouts[0])
        assertEquals("222814" to ObdTransport.DEFAULT_TIMEOUT_MILLIS, obdTimeouts[1])
        assertEquals("222815" to ObdTransport.DEFAULT_TIMEOUT_MILLIS, obdTimeouts[2])
        assertEquals("222816" to ObdTransport.DEFAULT_TIMEOUT_MILLIS, obdTimeouts[3])
    }

    @Test
    fun `cleanAdapterBanner strips echoed ATZ, collapses control chars, and falls back when empty`() {
        assertEquals("ELM327 v1.5", Elm327Client.cleanAdapterBanner("ATZ   ELM327 v1.5"))
        assertEquals("ELM327 v2.1", Elm327Client.cleanAdapterBanner("\u0000atz\r\r\n  ELM327  v2.1\r\n"))
        assertEquals("ELM327 v1.5 (Mock Focus 3)", Elm327Client.cleanAdapterBanner("ELM327 v1.5 (Mock Focus 3)"))
        assertEquals(Elm327Client.DEFAULT_ADAPTER_BANNER, Elm327Client.cleanAdapterBanner(""))
        assertEquals(Elm327Client.DEFAULT_ADAPTER_BANNER, Elm327Client.cleanAdapterBanner("  \r\n\t "))
        assertEquals(Elm327Client.DEFAULT_ADAPTER_BANNER, Elm327Client.cleanAdapterBanner("ATZ"))
        assertEquals("ATZILLA v1.0", Elm327Client.cleanAdapterBanner("ATZILLA v1.0"))
    }

    @Test
    fun `initialize returns cleaned adapter banner while preserving raw ATZ RX log`() = runTest {
        val rawAtz = "ATZ\r\rELM327 v1.5"
        val transport = object : ObdTransport {
            override val name: String = "Echoing ELM"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
                if (command == "ATZ") rawAtz else "OK"

            override suspend fun disconnect() {
                isConnected = false
            }
        }
        val logs = mutableListOf<ObdLogEntry>()
        val client = Elm327Client(
            transport = transport,
            clock = { 1_000L },
            onLog = { logs += it },
        )

        transport.connect()
        val banner = client.initialize()

        assertEquals("ELM327 v1.5", banner)
        assertTrue(logs.any { it.direction == ObdLogEntry.Direction.RX && it.payload == rawAtz })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `default transient retry backoff waits 150ms before retrying once`() = runTest {
        var attempts = 0
        val attemptTimes = mutableListOf<Long>()
        val transport = object : ObdTransport {
            override val name: String = "Retry Timing Spy"
            override var isConnected: Boolean = false
                private set

            override suspend fun connect() {
                isConnected = true
            }

            override suspend fun sendCommand(command: String, timeoutMillis: Long): String =
                when (command) {
                    "ATZ" -> "ELM327 v1.5"
                    "222813" -> {
                        attempts++
                        attemptTimes += testScheduler.currentTime
                        if (attempts == 1) "CAN ERROR" else "6228130278"
                    }
                    else -> "OK"
                }

            override suspend fun disconnect() {
                isConnected = false
            }
        }

        val client = Elm327Client(transport = transport, interCommandDelayMillis = 0L)
        transport.connect()
        client.initialize()
        val reading = client.readWheel(Wheel.FRONT_LEFT)

        assertEquals(150L, Elm327Client.DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS)
        assertEquals(1, Elm327Client.DEFAULT_MAX_TRANSIENT_RETRIES)
        assertTrue(reading.isAvailable)
        assertEquals(2, attempts)
        assertEquals(150L, attemptTimes[1] - attemptTimes[0])
    }
}
