package io.github.dergachovda.focus3tpms.obd

import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import io.github.dergachovda.focus3tpms.transport.ObdTransportException
import kotlinx.coroutines.delay

/**
 * High-level ELM327 + UDS Mode 22 client for polling Ford Focus 3 TPMS readings.
 */
class Elm327Client(
    private val transport: ObdTransport,
    private val obdHeader: String = Focus3TpmsConfig.OBD_HEADER,
    private val protocolCommand: String = DEFAULT_PROTOCOL_COMMAND,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onLog: (ObdLogEntry) -> Unit = {},
    private val interCommandDelayMillis: Long = DEFAULT_INTER_COMMAND_DELAY_MILLIS,
    private val transientErrorRetryDelayMillis: Long = DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS,
    private val maxTransientRetries: Int = DEFAULT_MAX_TRANSIENT_RETRIES,
) {

    private var hasCompletedFirstObdQuery: Boolean = false

    @Throws(ObdTransportException::class)
    suspend fun initialize(): String {
        hasCompletedFirstObdQuery = false
        log(ObdLogEntry.Direction.INFO, "Initializing ${transport.name} (header $obdHeader)")
        val rawAdapterId = sendLogged("ATZ", timeoutMillis = RESET_TIMEOUT_MILLIS)
        sendLogged("ATE0")
        sendLogged("ATL0")
        sendLogged("ATS0")
        sendLogged(protocolCommand)
        sendLogged("ATSH $obdHeader")
        return cleanAdapterBanner(rawAdapterId)
    }

    @Throws(ObdTransportException::class)
    suspend fun readWheel(wheel: Focus3TpmsConfig.Wheel): WheelReading {
        for (attempt in 0..maxTransientRetries) {
            val timeout = if (!hasCompletedFirstObdQuery) {
                FIRST_OBD_COMMAND_TIMEOUT_MILLIS
            } else {
                ObdTransport.DEFAULT_TIMEOUT_MILLIS
            }
            val raw = sendLogged(wheel.pid, timeoutMillis = timeout)
            hasCompletedFirstObdQuery = true

            when (val parsed = UdsResponseParser.parseMode22TwoBytePayload(wheel.pid, raw)) {
                is UdsParseResult.TwoBytePayload -> {
                    if (attempt > 0) {
                        log(ObdLogEntry.Direction.INFO, "${wheel.shortName}: recovered on retry $attempt")
                    }
                    return WheelReading(
                        wheel = wheel,
                        byteA = parsed.byteA,
                        byteB = parsed.byteB,
                        timestampMillis = clock(),
                    )
                }
                is UdsParseResult.Error -> {
                    if (attempt < maxTransientRetries && UdsResponseParser.isTransientError(parsed.reason)) {
                        log(
                            ObdLogEntry.Direction.INFO,
                            "${wheel.shortName}: ${parsed.reason} (retrying ${attempt + 1}/$maxTransientRetries)",
                        )
                        if (transientErrorRetryDelayMillis > 0L) {
                            delay(transientErrorRetryDelayMillis)
                        }
                        continue
                    }
                    log(ObdLogEntry.Direction.ERROR, "${wheel.shortName}: ${parsed.reason}")
                    return WheelReading(
                        wheel = wheel,
                        byteA = null,
                        byteB = null,
                        timestampMillis = clock(),
                        error = parsed.reason,
                    )
                }
            }
        }
        error("Unreachable")
    }

    @Throws(ObdTransportException::class)
    suspend fun readAllWheels(): TpmsSnapshot {
        val results = linkedMapOf<Focus3TpmsConfig.Wheel, WheelReading>()
        Focus3TpmsConfig.wheelPids.forEachIndexed { index, wheel ->
            if (index > 0 && interCommandDelayMillis > 0L) {
                delay(interCommandDelayMillis)
            }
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
        val DEFAULT_PROTOCOL_COMMAND: String get() = AppConfig.obd.protocolCommand
        val DEFAULT_ADAPTER_BANNER: String get() = AppConfig.obd.defaultAdapterBanner
        val RESET_TIMEOUT_MILLIS: Long get() = AppConfig.obd.resetTimeoutMillis
        val FIRST_OBD_COMMAND_TIMEOUT_MILLIS: Long get() = AppConfig.obd.firstCommandTimeoutMillis
        val DEFAULT_INTER_COMMAND_DELAY_MILLIS: Long get() = AppConfig.obd.interCommandDelayMillis
        val DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS: Long get() = AppConfig.obd.transientRetryDelayMillis
        val DEFAULT_MAX_TRANSIENT_RETRIES: Int get() = AppConfig.obd.maxTransientRetries

        private val WHITESPACE_REGEX = Regex("\\s+")
        private val ECHOED_ATZ_REGEX = Regex("^ATZ(?:\\s+|$)", RegexOption.IGNORE_CASE)

        /**
         * Normalizes raw `ATZ` responses by replacing control characters, collapsing whitespace,
         * and stripping an optional echoed `ATZ` prefix before `ATE0` takes effect.
         */
        fun cleanAdapterBanner(raw: String): String {
            val normalized = raw
                .map { ch -> if (ch.isISOControl()) ' ' else ch }
                .joinToString("")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
                .replaceFirst(ECHOED_ATZ_REGEX, "")
                .trim()
            return normalized.ifEmpty { DEFAULT_ADAPTER_BANNER }
        }
    }
}
