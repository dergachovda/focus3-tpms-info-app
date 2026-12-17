package io.github.dergachovda.focus3tpms.obd

import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdTransportException

/**
 * High-level ELM327 + UDS Mode 22 client for polling Ford Focus 3 TPMS readings.
 */
class Elm327Client(
    private val transport: ObdTransport,
    private val obdHeader: String = Focus3TpmsConfig.OBD_HEADER,
    private val protocolCommand: String = DEFAULT_PROTOCOL_COMMAND,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onLog: (ObdLogEntry) -> Unit = {},
) {

    @Throws(ObdTransportException::class)
    suspend fun initialize(): String {
        log(ObdLogEntry.Direction.INFO, "Initializing ${transport.name} (header $obdHeader)")
        val adapterId = sendLogged("ATZ", timeoutMillis = RESET_TIMEOUT_MILLIS)
        sendLogged("ATE0")
        sendLogged("ATL0")
        sendLogged("ATS0")
        sendLogged(protocolCommand)
        sendLogged("ATSH $obdHeader")
        return adapterId
    }

    suspend fun readWheel(wheel: Focus3TpmsConfig.Wheel): WheelReading {
        val timestamp = clock()
        return try {
            val raw = sendLogged(wheel.pid)
            when (val parsed = UdsResponseParser.parseMode22TwoBytePayload(wheel.pid, raw)) {
                is UdsParseResult.TwoBytePayload -> WheelReading(
                    wheel = wheel,
                    byteA = parsed.byteA,
                    byteB = parsed.byteB,
                    timestampMillis = timestamp,
                )
                is UdsParseResult.Error -> {
                    log(ObdLogEntry.Direction.ERROR, "${wheel.shortName}: ${parsed.reason}")
                    WheelReading(
                        wheel = wheel,
                        byteA = null,
                        byteB = null,
                        timestampMillis = timestamp,
                        error = parsed.reason,
                    )
                }
            }
        } catch (e: ObdTransportException) {
            log(ObdLogEntry.Direction.ERROR, "${wheel.shortName}: ${e.message}")
            WheelReading(
                wheel = wheel,
                byteA = null,
                byteB = null,
                timestampMillis = timestamp,
                error = e.message ?: "Transport error",
            )
        }
    }

    suspend fun readAllWheels(): TpmsSnapshot {
        val results = linkedMapOf<Focus3TpmsConfig.Wheel, WheelReading>()
        for (wheel in Focus3TpmsConfig.wheelPids) {
            results[wheel] = readWheel(wheel)
        }
        return TpmsSnapshot(
            readings = results,
            updatedAtMillis = clock(),
        )
    }

    private suspend fun sendLogged(
        command: String,
        timeoutMillis: Long = ObdTransport.DEFAULT_TIMEOUT_MILLIS,
    ): String {
        log(ObdLogEntry.Direction.TX, command)
        val response = transport.sendCommand(command, timeoutMillis)
        log(ObdLogEntry.Direction.RX, response)
        return response
    }

    private fun log(direction: ObdLogEntry.Direction, payload: String) {
        onLog(
            ObdLogEntry(
                timestampMillis = clock(),
                direction = direction,
                payload = payload,
            ),
        )
    }

    companion object {
        const val DEFAULT_PROTOCOL_COMMAND: String = "ATSP0"
        const val RESET_TIMEOUT_MILLIS: Long = 5_000L
    }
}
