package io.github.dergachovda.focus3tpms.logging

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTelemetryInfoTest {

    @Test
    fun `formatDeviceModel deduplicates repeated manufacturer prefix case-insensitively`() {
        assertEquals(
            "motorola edge 50 neo",
            AppTelemetryInfo.formatDeviceModel("motorola", "motorola edge 50 neo"),
        )
        assertEquals(
            "motorola edge 50 neo",
            AppTelemetryInfo.formatDeviceModel("Motorola", "motorola edge 50 neo"),
        )
        assertEquals(
            "Google Pixel 8",
            AppTelemetryInfo.formatDeviceModel("Google", "Pixel 8"),
        )
        assertEquals(
            "Google",
            AppTelemetryInfo.formatDeviceModel("Google", "Google"),
        )
        assertEquals(
            "Pixel 8",
            AppTelemetryInfo.formatDeviceModel("  ", "Pixel 8"),
        )
        assertEquals(
            "Google",
            AppTelemetryInfo.formatDeviceModel("Google", "  "),
        )
        assertEquals(
            "unknown",
            AppTelemetryInfo.formatDeviceModel(null, null),
        )
        assertEquals(
            "Moto Motorola Edge",
            AppTelemetryInfo.formatDeviceModel("Moto", "Motorola Edge"),
        )
    }
}
