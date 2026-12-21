package io.github.dergachovda.focus3tpms.transport

import java.io.IOException

/**
 * Pluggable transport abstraction for ELM327-compatible OBD-II adapters.
 * Kept UI-agnostic so it can be shared across phone, head-unit, and Wear OS modules.
 */
interface ObdTransport {
    val name: String
    val isConnected: Boolean

    @Throws(ObdTransportException::class)
    suspend fun connect()

    /**
     * Sends a single AT or OBD-II/UDS command (without trailing `\r`) and returns
     * the raw adapter response up to (but excluding) the `>` prompt.
     */
    @Throws(ObdTransportException::class)
    suspend fun sendCommand(command: String, timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS): String

    suspend fun disconnect()

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS: Long = 3_000L
    }
}

open class ObdTransportException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class ObdDisconnectedException(
    message: String,
    cause: Throwable? = null,
) : ObdTransportException(message, cause)

class ObdTimeoutException(
    message: String,
    cause: Throwable? = null,
) : ObdTransportException(message, cause)
