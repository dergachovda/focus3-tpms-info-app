package io.github.dergachovda.focus3tpms.config

import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.logging.RotatingFileLogStore
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.transport.ObdTransport
import io.github.dergachovda.focus3tpms.ui.TpmsSettings
import java.io.StringReader
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {

    @Test
    fun `AppConfig current loads expected values from application properties`() {
        val cfg = AppConfig.current

        assertEquals(3_000L, cfg.polling.defaultMillis)
        assertEquals(3_000L, cfg.polling.minMillis)
        assertEquals(30_000L, cfg.polling.maxMillis)
        assertEquals(listOf(3_000L, 5_000L, 10_000L, 15_000L, 30_000L), cfg.polling.presetsMillis)

        assertEquals(PressureUnit.BAR, cfg.display.defaultUnit)
        assertTrue(cfg.display.keepScreenOnWhenConnected)
        assertFalse(cfg.display.autoConnectLastAdapter)
        assertEquals(15_000L, cfg.dashboard.minStaleAfterMillis)
        assertEquals(3, cfg.dashboard.stalePollingMultiplier)

        assertEquals(1.9, cfg.thresholds.lowBar, 0.0001)
        assertEquals(2.1, cfg.thresholds.warningLowBar, 0.0001)
        assertEquals(2.8, cfg.thresholds.highBar, 0.0001)

        assertEquals("726", cfg.obd.header)
        assertEquals("ATSP0", cfg.obd.protocolCommand)
        assertEquals("ELM327", cfg.obd.defaultAdapterBanner)
        assertEquals(3_000L, cfg.obd.commandTimeoutMillis)
        assertEquals(5_000L, cfg.obd.resetTimeoutMillis)
        assertEquals(5_000L, cfg.obd.firstCommandTimeoutMillis)
        assertEquals(25L, cfg.obd.interCommandDelayMillis)
        assertEquals(150L, cfg.obd.transientRetryDelayMillis)
        assertEquals(1, cfg.obd.maxTransientRetries)
        assertEquals(2, cfg.obd.maxTransientHoldPolls)

        assertFalse(cfg.logging.debugEnabled)
        assertTrue(cfg.logging.maskMacOnExport)
        assertEquals(7, cfg.logging.retentionDefaultDays)
        assertEquals(1, cfg.logging.retentionMinDays)
        assertEquals(365, cfg.logging.retentionMaxDays)
        assertEquals(listOf(1, 7, 30, 90), cfg.logging.retentionPresetsDays)
        assertEquals(200, cfg.logging.maxUiEntries)
        assertEquals(2L * 1024L * 1024L, cfg.logging.maxFileBytes)
        assertEquals(10L * 1024L * 1024L, cfg.logging.maxTotalBytes)

        assertEquals(1_000L, cfg.lifecycle.shutdownTimeoutMillis)
    }

    @Test
    fun `model and client defaults reflect AppConfig`() {
        val cfg = AppConfig.current
        val settings = TpmsSettings()
        val thresholds = PressureThresholds()

        assertEquals(cfg.display.defaultUnit, settings.unit)
        assertEquals(cfg.polling.defaultMillis, settings.pollingIntervalMillis)
        assertEquals(cfg.polling.minMillis, TpmsSettings.MIN_POLLING_INTERVAL_MS)
        assertEquals(cfg.polling.maxMillis, TpmsSettings.MAX_POLLING_INTERVAL_MS)
        assertEquals(cfg.polling.presetsMillis, TpmsSettings.POLLING_INTERVAL_PRESETS_MS)
        assertEquals(cfg.display.keepScreenOnWhenConnected, settings.keepScreenOnWhenConnected)
        assertEquals(cfg.display.autoConnectLastAdapter, settings.autoConnectLastAdapter)
        assertEquals(cfg.logging.debugEnabled, settings.debugLoggingEnabled)
        assertEquals(cfg.logging.retentionDefaultDays, settings.logRetentionDays)
        assertEquals(cfg.logging.maskMacOnExport, settings.maskMacOnExport)

        assertEquals(cfg.thresholds.lowBar, thresholds.lowBar, 0.0001)
        assertEquals(cfg.thresholds.warningLowBar, thresholds.warningLowBar, 0.0001)
        assertEquals(cfg.thresholds.highBar, thresholds.highBar, 0.0001)

        assertEquals(cfg.obd.header, Focus3TpmsConfig.OBD_HEADER)
        assertEquals(cfg.obd.commandTimeoutMillis, ObdTransport.DEFAULT_TIMEOUT_MILLIS)
        assertEquals(cfg.obd.protocolCommand, Elm327Client.DEFAULT_PROTOCOL_COMMAND)
        assertEquals(cfg.obd.defaultAdapterBanner, Elm327Client.DEFAULT_ADAPTER_BANNER)
        assertEquals(cfg.obd.resetTimeoutMillis, Elm327Client.RESET_TIMEOUT_MILLIS)
        assertEquals(cfg.obd.firstCommandTimeoutMillis, Elm327Client.FIRST_OBD_COMMAND_TIMEOUT_MILLIS)
        assertEquals(cfg.obd.interCommandDelayMillis, Elm327Client.DEFAULT_INTER_COMMAND_DELAY_MILLIS)
        assertEquals(cfg.obd.transientRetryDelayMillis, Elm327Client.DEFAULT_TRANSIENT_RETRY_DELAY_MILLIS)
        assertEquals(cfg.obd.maxTransientRetries, Elm327Client.DEFAULT_MAX_TRANSIENT_RETRIES)

        assertEquals(cfg.logging.maxFileBytes, RotatingFileLogStore.DEFAULT_MAX_FILE_BYTES)
        assertEquals(cfg.logging.maxTotalBytes, RotatingFileLogStore.DEFAULT_MAX_TOTAL_BYTES)
    }

    @Test
    fun `load rejects missing key`() {
        val props = baseProperties().apply { remove("tpms.polling.default-ms") }
        assertThrows(IllegalStateException::class.java) {
            AppConfig.load(props)
        }
    }

    @Test
    fun `load rejects invalid number`() {
        val props = baseProperties().apply { setProperty("tpms.polling.default-ms", "not-a-long") }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(props)
        }
    }

    @Test
    fun `load rejects invalid pressure unit enum`() {
        val props = baseProperties().apply { setProperty("tpms.display.default-unit", "ATM") }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(props)
        }
    }

    @Test
    fun `load rejects out-of-range polling default and preset`() {
        val badDefault = baseProperties().apply { setProperty("tpms.polling.default-ms", "1000") }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(badDefault)
        }

        val badPreset = baseProperties().apply { setProperty("tpms.polling.presets-ms", "3000,60000") }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(badPreset)
        }
    }

    @Test
    fun `load rejects invalid threshold ordering`() {
        val props = baseProperties().apply {
            setProperty("tpms.thresholds.low-bar", "2.5")
            setProperty("tpms.thresholds.warning-low-bar", "2.1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(props)
        }
    }

    @Test
    fun `load rejects maxTotalBytes smaller than maxFileBytes`() {
        val props = baseProperties().apply {
            setProperty("tpms.logging.max-file-bytes", "2000")
            setProperty("tpms.logging.max-total-bytes", "1000")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AppConfig.load(props)
        }
    }

    private fun baseProperties(): Properties {
        val stream = AppConfig::class.java.getResourceAsStream(AppConfig.RESOURCE_PATH)
            ?: error("Missing ${AppConfig.RESOURCE_PATH}")
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return Properties().apply { load(StringReader(text)) }
    }
}
