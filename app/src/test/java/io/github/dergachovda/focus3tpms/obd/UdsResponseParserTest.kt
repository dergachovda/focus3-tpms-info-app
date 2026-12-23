package io.github.dergachovda.focus3tpms.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UdsResponseParserTest {

    @Test
    fun `parses spaced single-frame UDS Mode 22 response`() {
        val result = UdsResponseParser.parseMode22TwoBytePayload(
            requestedPid = "222813",
            rawResponse = "62 28 13 02 7E",
        )
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x7E), result)
    }

    @Test
    fun `parses unspaced ATS0 response`() {
        val result = UdsResponseParser.parseMode22TwoBytePayload(
            requestedPid = "222814",
            rawResponse = "6228140284",
        )
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x84), result)
    }

    @Test
    fun `parses response with 11-bit CAN header spaced and unspaced`() {
        val spaced = UdsResponseParser.parseMode22TwoBytePayload(
            requestedPid = "222815",
            rawResponse = "72E 05 62 28 15 02 6F",
        )
        val unspaced = UdsResponseParser.parseMode22TwoBytePayload(
            requestedPid = "222815",
            rawResponse = "72E05622815026F",
        )
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x6F), spaced)
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x6F), unspaced)
    }

    @Test
    fun `parses response with echo and SEARCHING banner`() {
        val raw = "222816\rSEARCHING...\r62 28 16 02 78"
        val result = UdsResponseParser.parseMode22TwoBytePayload("222816", raw)
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x78), result)
    }

    @Test
    fun `parses multi-frame ISO-TP response`() {
        val raw = """
            007
            0: 62 28 13 02 7E 00
            1: 00 00 00 00 00 00 00
        """.trimIndent()
        val result = UdsResponseParser.parseMode22TwoBytePayload("222813", raw)
        assertEquals(UdsParseResult.TwoBytePayload(0x02, 0x7E), result)
    }

    @Test
    fun `returns error on NO DATA and STOPPED`() {
        val noData = UdsResponseParser.parseMode22TwoBytePayload("222813", "NO DATA")
        val stopped = UdsResponseParser.parseMode22TwoBytePayload("222813", "STOPPED")

        assertTrue(noData is UdsParseResult.Error)
        assertEquals("NO DATA", (noData as UdsParseResult.Error).reason)

        assertTrue(stopped is UdsParseResult.Error)
        assertEquals("STOPPED", (stopped as UdsParseResult.Error).reason)
    }

    @Test
    fun `returns error on UDS negative response 7F 22`() {
        val result = UdsResponseParser.parseMode22TwoBytePayload("222813", "7F 22 31")
        assertTrue(result is UdsParseResult.Error)
        assertTrue((result as UdsParseResult.Error).reason.contains("7F 22 31"))
    }

    @Test
    fun `returns error on truncated payload`() {
        val result = UdsResponseParser.parseMode22TwoBytePayload("222813", "62 28 13 02")
        assertTrue(result is UdsParseResult.Error)
        assertTrue((result as UdsParseResult.Error).reason.contains("Truncated"))
    }

    @Test
    fun `recognizes BUS BUSY as error and classifies transient adapter errors`() {
        val busBusy = UdsResponseParser.parseMode22TwoBytePayload("222813", "BUS BUSY")
        assertTrue(busBusy is UdsParseResult.Error)
        assertEquals("BUS BUSY", (busBusy as UdsParseResult.Error).reason)

        assertTrue(UdsResponseParser.isTransientError("CAN ERROR"))
        assertTrue(UdsResponseParser.isTransientError("BUS BUSY"))
        assertTrue(UdsResponseParser.isTransientError("STOPPED"))
        assertTrue(UdsResponseParser.isTransientError("BUFFER FULL"))
        assertTrue(UdsResponseParser.isTransientError("DATA ERROR"))
        assertTrue(UdsResponseParser.isTransientError("FB ERROR"))

        org.junit.Assert.assertFalse(UdsResponseParser.isTransientError("NO DATA"))
        org.junit.Assert.assertFalse(UdsResponseParser.isTransientError("UNABLE TO CONNECT"))
        org.junit.Assert.assertFalse(UdsResponseParser.isTransientError("UDS negative response (7F 22 31)"))
    }
}
