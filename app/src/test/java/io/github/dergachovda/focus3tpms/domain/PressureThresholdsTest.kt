package io.github.dergachovda.focus3tpms.domain

import io.github.dergachovda.focus3tpms.ui.screens.formatThresholdForUnit
import io.github.dergachovda.focus3tpms.ui.screens.parseDecimalInput
import io.github.dergachovda.focus3tpms.ui.screens.validateObdConfigInput
import io.github.dergachovda.focus3tpms.ui.screens.validateThresholdsInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PressureThresholdsTest {

    @Test
    fun `PressureUnit fromBar and toBar round-trip for BAR PSI and kPa`() {
        val bar = 2.20
        assertEquals(2.20, PressureUnit.BAR.fromBar(bar), 0.0001)
        assertEquals(bar, PressureUnit.BAR.toBar(PressureUnit.BAR.fromBar(bar)), 0.0001)

        val psi = PressureUnit.PSI.fromBar(bar)
        assertEquals(31.9, psi, 0.0001)
        assertEquals(bar, PressureUnit.PSI.toBar(psi), 0.0001)

        val kpa = PressureUnit.KPA.fromBar(bar)
        assertEquals(220.0, kpa, 0.0001)
        assertEquals(bar, PressureUnit.KPA.toBar(kpa), 0.0001)
    }

    @Test
    fun `parseDecimalInput normalizes decimal comma and rejects invalid text`() {
        assertEquals(1.9, parseDecimalInput("1,9")!!, 0.0001)
        assertEquals(2.15, parseDecimalInput(" 2.15 ")!!, 0.0001)
        assertNull(parseDecimalInput(""))
        assertNull(parseDecimalInput("abc"))
        assertNull(parseDecimalInput("NaN"))
    }

    @Test
    fun `validateThresholdsInput accepts valid BAR PSI kPa inputs with decimal comma`() {
        val barResult = validateThresholdsInput("1,9", "2,1", "2,8", PressureUnit.BAR)
        val barThresholds = barResult.thresholdsBar
        assertNotNull(barThresholds)
        assertEquals(1.9, barThresholds!!.lowBar, 0.0001)
        assertEquals(2.1, barThresholds.warningLowBar, 0.0001)
        assertEquals(2.8, barThresholds.highBar, 0.0001)

        val psiResult = validateThresholdsInput("27,55", "30,45", "40,60", PressureUnit.PSI)
        val psiThresholds = psiResult.thresholdsBar
        assertNotNull(psiThresholds)
        assertEquals(1.9, psiThresholds!!.lowBar, 0.001)
        assertEquals(2.1, psiThresholds.warningLowBar, 0.001)
        assertEquals(2.8, psiThresholds.highBar, 0.001)

        val kpaResult = validateThresholdsInput("190", "210", "280", PressureUnit.KPA)
        val kpaThresholds = kpaResult.thresholdsBar
        assertNotNull(kpaThresholds)
        assertEquals(1.9, kpaThresholds!!.lowBar, 0.0001)
        assertEquals(2.1, kpaThresholds.warningLowBar, 0.0001)
        assertEquals(2.8, kpaThresholds.highBar, 0.0001)
    }

    @Test
    fun `validateThresholdsInput rejects empty non-positive and out-of-order inputs`() {
        val emptyResult = validateThresholdsInput("", "2.1", "2.8", PressureUnit.BAR)
        assertNull(emptyResult.thresholdsBar)
        assertNotNull(emptyResult.lowError)

        val nonPositiveResult = validateThresholdsInput("0", "2.1", "2.8", PressureUnit.BAR)
        assertNull(nonPositiveResult.thresholdsBar)
        assertNotNull(nonPositiveResult.lowError)

        val warnLessThanLow = validateThresholdsInput("2.2", "2.0", "2.8", PressureUnit.BAR)
        assertNull(warnLessThanLow.thresholdsBar)
        assertNotNull(warnLessThanLow.warnError)

        val highNotGreaterThanWarn = validateThresholdsInput("1.9", "2.5", "2.5", PressureUnit.BAR)
        assertNull(highNotGreaterThanWarn.thresholdsBar)
        assertNotNull(highNotGreaterThanWarn.highError)
    }

    @Test
    fun `formatThresholdForUnit formats BAR PSI and kPa cleanly`() {
        assertEquals("1.90", formatThresholdForUnit(1.9, PressureUnit.BAR))
        assertEquals("27.55", formatThresholdForUnit(1.9, PressureUnit.PSI))
        assertEquals("190", formatThresholdForUnit(1.9, PressureUnit.KPA))
    }

    @Test
    fun `validateObdConfigInput trims uppercases and rejects blank values`() {
        val invalid = validateObdConfigInput(" ", "")
        assertNull(invalid.header)
        assertNull(invalid.protocol)
        assertNotNull(invalid.headerError)
        assertNotNull(invalid.protocolError)

        val valid = validateObdConfigInput(" 726 ", " atsp6 ")
        assertEquals("726", valid.header)
        assertEquals("ATSP6", valid.protocol)
        assertNull(valid.headerError)
        assertNull(valid.protocolError)
    }
}
