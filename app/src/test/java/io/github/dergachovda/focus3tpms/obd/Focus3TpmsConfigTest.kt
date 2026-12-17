package io.github.dergachovda.focus3tpms.obd

import org.junit.Assert.assertEquals
import org.junit.Test

class Focus3TpmsConfigTest {

    @Test
    fun `rawPressure and unit conversions match verified Focus 3 formulas`() {
        // 0x027E = 638; raw = 638 + 22 = 660 -> 220 kPa -> 2.20 BAR -> 31.9 PSI
        val byteA = 0x02
        val byteB = 0x7E

        assertEquals(660, Focus3TpmsConfig.rawPressure(byteA, byteB))
        assertEquals(220.0, Focus3TpmsConfig.toKpa(byteA, byteB), 0.001)
        assertEquals(2.20, Focus3TpmsConfig.toBar(byteA, byteB), 0.001)
        assertEquals(31.9, Focus3TpmsConfig.toPsi(byteA, byteB), 0.01)
    }

    @Test
    fun `all four Focus 3 wheel PIDs are configured under header 726`() {
        assertEquals("726", Focus3TpmsConfig.OBD_HEADER)
        assertEquals(
            listOf("222813", "222814", "222815", "222816"),
            Focus3TpmsConfig.wheelPids.map { it.pid },
        )
    }
}
