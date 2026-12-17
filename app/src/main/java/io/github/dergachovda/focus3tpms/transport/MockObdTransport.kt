package io.github.dergachovda.focus3tpms.transport

import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Offline ELM327 + Ford Focus 3 BCM (header 726) simulator for emulator/UI development and tests.
 */
class MockObdTransport(
    private val wheelPressuresBar: Map<Wheel, Double?> = DEFAULT_PRESSURES_BAR,
    private val responseDelayMillis: Long = 40L,
    private val enableDrift: Boolean = false,
    private val random: Random = Random.Default,
) : ObdTransport {

    override val name: String = "Mock Focus 3 ELM327"

    @Volatile
    private var connected: Boolean = false
    override val isConnected: Boolean
        get() = connected

    private var spacesEnabled: Boolean = true
    private var activeHeader: String = "7DF"
    private val receivedCommandsInternal = mutableListOf<String>()
    val receivedCommands: List<String>
        get() = receivedCommandsInternal.toList()

    override suspend fun connect() {
        if (responseDelayMillis > 0) delay(responseDelayMillis)
        connected = true
    }

    override suspend fun sendCommand(command: String, timeoutMillis: Long): String {
        if (!connected) {
            throw ObdTransportException("Mock transport is not connected")
        }
        val normalized = command.trim().uppercase()
        receivedCommandsInternal += normalized

        if (responseDelayMillis > 0) delay(responseDelayMillis)

        return when {
            normalized == "ATZ" -> {
                spacesEnabled = true
                activeHeader = "7DF"
                "ELM327 v1.5 (Mock Focus 3)"
            }
            normalized == "ATS0" -> {
                spacesEnabled = false
                "OK"
            }
            normalized == "ATS1" -> {
                spacesEnabled = true
                "OK"
            }
            normalized.startsWith("ATSH") -> {
                activeHeader = normalized.removePrefix("ATSH").trim()
                "OK"
            }
            normalized.startsWith("AT") -> "OK"
            else -> handleObdQuery(normalized)
        }
    }

    override suspend fun disconnect() {
        connected = false
    }

    private fun handleObdQuery(pidCommand: String): String {
        val compactPid = pidCommand.replace(" ", "")
        if (activeHeader != Focus3TpmsConfig.OBD_HEADER) {
            return "NO DATA"
        }
        val wheel = Focus3TpmsConfig.wheelPids.firstOrNull { it.pid == compactPid }
            ?: return "NO DATA"

        val baseBar = wheelPressuresBar[wheel] ?: return "NO DATA"
        val pressureBar = if (enableDrift) {
            (baseBar + random.nextDouble(-0.02, 0.02)).coerceAtLeast(0.1)
        } else {
            baseBar
        }

        val (byteA, byteB) = encodeBarToBytes(pressureBar)
        val pidHigh = compactPid.substring(2, 4)
        val pidLow = compactPid.substring(4, 6)
        val bytes = listOf(
            "62",
            pidHigh,
            pidLow,
            byteA.toString(16).uppercase().padStart(2, '0'),
            byteB.toString(16).uppercase().padStart(2, '0'),
        )
        return if (spacesEnabled) bytes.joinToString(" ") else bytes.joinToString("")
    }

    companion object {
        val DEFAULT_PRESSURES_BAR: Map<Wheel, Double?> = mapOf(
            Wheel.FRONT_LEFT to 2.20,
            Wheel.FRONT_RIGHT to 2.22,
            Wheel.REAR_RIGHT to 2.15,
            Wheel.REAR_LEFT to 2.18,
        )

        /**
         * Inverts `BAR = ((A * 256) + B + 22) / 300` into `(A, B)`.
         */
        fun encodeBarToBytes(pressureBar: Double): Pair<Int, Int> {
            val encoded = ((pressureBar * 300.0).roundToInt() - 22).coerceIn(0, 0xFFFF)
            val byteA = (encoded shr 8) and 0xFF
            val byteB = encoded and 0xFF
            return byteA to byteB
        }
    }
}
