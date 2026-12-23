package io.github.dergachovda.focus3tpms.obd

sealed interface UdsParseResult {
    data class TwoBytePayload(val byteA: Int, val byteB: Int) : UdsParseResult
    data class Error(val reason: String, val rawResponse: String) : UdsParseResult
}

/**
 * Parses ELM327 responses for UDS Mode 22 (ReadDataByIdentifier) requests.
 * Handles spaced/unspaced hex, echoed commands, SEARCHING... banners,
 * 11-bit CAN headers (e.g. 72E), multi-frame ISO-TP frames, and UDS 7F errors.
 */
object UdsResponseParser {

    private val ADAPTER_ERRORS = listOf(
        "NO DATA",
        "STOPPED",
        "UNABLE TO CONNECT",
        "CAN ERROR",
        "BUS BUSY",
        "BUS INIT",
        "BUFFER FULL",
        "DATA ERROR",
        "FB ERROR",
        "ACT ALERT",
        "LV RESET",
        "ERR",
    )

    private val TRANSIENT_ADAPTER_ERRORS = setOf(
        "CAN ERROR",
        "BUS BUSY",
        "STOPPED",
        "BUFFER FULL",
        "DATA ERROR",
        "FB ERROR",
    )

    fun isTransientError(reason: String): Boolean =
        reason.trim().uppercase() in TRANSIENT_ADAPTER_ERRORS

    private val ISO_TP_LINE_PREFIX = Regex("^\\s*[0-9A-Fa-f]+:\\s*")
    private val HEX_ONLY = Regex("^[0-9A-Fa-f]+$")

    fun parseMode22TwoBytePayload(requestedPid: String, rawResponse: String): UdsParseResult {
        val cleanPid = requestedPid.trim().uppercase().removePrefix("0X").replace(" ", "")
        if (cleanPid.length != 6 || !cleanPid.startsWith("22") || !HEX_ONLY.matches(cleanPid)) {
            return UdsParseResult.Error("Invalid Mode 22 PID: $requestedPid", rawResponse)
        }

        val normalizedRaw = rawResponse.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalizedRaw.isEmpty() || normalizedRaw == "?") {
            return UdsParseResult.Error("Empty or unrecognized adapter response", rawResponse)
        }

        val upperRaw = normalizedRaw.uppercase()
        for (errorToken in ADAPTER_ERRORS) {
            if (upperRaw.contains(errorToken)) {
                return UdsParseResult.Error(errorToken, rawResponse)
            }
        }

        val hexPayload = extractHexPayload(normalizedRaw, cleanPid)
        val expectedHeader = "62" + cleanPid.substring(2) // e.g. 222813 -> 622813

        val headerIndex = hexPayload.indexOf(expectedHeader)
        if (headerIndex >= 0) {
            val dataStart = headerIndex + expectedHeader.length
            if (hexPayload.length < dataStart + 4) {
                return UdsParseResult.Error(
                    "Truncated UDS response (expected 2 data bytes after $expectedHeader)",
                    rawResponse,
                )
            }
            val byteA = hexPayload.substring(dataStart, dataStart + 2).toInt(16)
            val byteB = hexPayload.substring(dataStart + 2, dataStart + 4).toInt(16)
            return UdsParseResult.TwoBytePayload(byteA = byteA, byteB = byteB)
        }

        // Check for UDS negative response: 7F 22 <NRC>
        val negativeIndex = hexPayload.indexOf("7F22")
        if (negativeIndex >= 0) {
            val nrc = if (hexPayload.length >= negativeIndex + 6) {
                hexPayload.substring(negativeIndex + 4, negativeIndex + 6)
            } else {
                "??"
            }
            return UdsParseResult.Error("UDS negative response (7F 22 $nrc)", rawResponse)
        }

        return UdsParseResult.Error("Expected $expectedHeader not found in response", rawResponse)
    }

    private fun extractHexPayload(normalizedRaw: String, cleanPid: String): String {
        val builder = StringBuilder()
        for (rawLine in normalizedRaw.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val upper = trimmed.uppercase()
            if (upper.startsWith("SEARCHING")) continue

            val withoutFrameIndex = ISO_TP_LINE_PREFIX.replaceFirst(upper, "")
            val compact = withoutFrameIndex.replace(" ", "")

            // Skip echoed request command line (e.g. "222813")
            if (compact == cleanPid) continue
            // Skip standalone ISO-TP byte-count header line (e.g. "007" or "010")
            if (compact.length == 3 && HEX_ONLY.matches(compact) && !trimmed.contains(':')) continue

            if (HEX_ONLY.matches(compact)) {
                builder.append(compact)
            }
        }
        return builder.toString()
    }
}
