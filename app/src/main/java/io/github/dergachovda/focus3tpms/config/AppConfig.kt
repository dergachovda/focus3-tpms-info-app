package io.github.dergachovda.focus3tpms.config

import io.github.dergachovda.focus3tpms.domain.PressureUnit
import java.io.InputStreamReader
import java.util.Locale
import java.util.Properties

data class PollingConfig(
    val defaultMillis: Long,
    val minMillis: Long,
    val maxMillis: Long,
    val presetsMillis: List<Long>,
) {
    init {
        require(minMillis > 0L) { "tpms.polling.min-ms must be > 0, was $minMillis" }
        require(maxMillis >= minMillis) {
            "tpms.polling.max-ms ($maxMillis) must be >= min-ms ($minMillis)"
        }
        require(defaultMillis in minMillis..maxMillis) {
            "tpms.polling.default-ms ($defaultMillis) must be in $minMillis..$maxMillis"
        }
        require(presetsMillis.isNotEmpty()) { "tpms.polling.presets-ms must not be empty" }
        require(presetsMillis.all { it in minMillis..maxMillis }) {
            "tpms.polling.presets-ms ($presetsMillis) must all be in $minMillis..$maxMillis"
        }
    }
}

data class DisplayConfig(
    val defaultUnit: PressureUnit,
    val keepScreenOnWhenConnected: Boolean,
    val autoConnectLastAdapter: Boolean,
)

data class DashboardConfig(
    val minStaleAfterMillis: Long,
    val stalePollingMultiplier: Int,
) {
    init {
        require(minStaleAfterMillis > 0L) {
            "tpms.dashboard.min-stale-after-ms must be > 0, was $minStaleAfterMillis"
        }
        require(stalePollingMultiplier >= 1) {
            "tpms.dashboard.stale-polling-multiplier must be >= 1, was $stalePollingMultiplier"
        }
    }
}

data class ThresholdsConfig(
    val lowBar: Double,
    val warningLowBar: Double,
    val highBar: Double,
) {
    init {
        require(lowBar.isFinite() && lowBar > 0.0) {
            "tpms.thresholds.low-bar must be finite and > 0, was $lowBar"
        }
        require(warningLowBar.isFinite() && warningLowBar >= lowBar) {
            "tpms.thresholds.warning-low-bar ($warningLowBar) must be >= low-bar ($lowBar)"
        }
        require(highBar.isFinite() && highBar > warningLowBar) {
            "tpms.thresholds.high-bar ($highBar) must be > warning-low-bar ($warningLowBar)"
        }
    }
}

data class ObdConfig(
    val header: String,
    val protocolCommand: String,
    val defaultAdapterBanner: String,
    val commandTimeoutMillis: Long,
    val resetTimeoutMillis: Long,
    val firstCommandTimeoutMillis: Long,
    val interCommandDelayMillis: Long,
    val transientRetryDelayMillis: Long,
    val maxTransientRetries: Int,
    val maxTransientHoldPolls: Int,
) {
    init {
        require(header.isNotBlank()) { "tpms.obd.header must not be blank" }
        require(protocolCommand.isNotBlank()) { "tpms.obd.protocol-command must not be blank" }
        require(defaultAdapterBanner.isNotBlank()) { "tpms.obd.default-adapter-banner must not be blank" }
        require(commandTimeoutMillis > 0L) {
            "tpms.obd.command-timeout-ms must be > 0, was $commandTimeoutMillis"
        }
        require(resetTimeoutMillis > 0L) {
            "tpms.obd.reset-timeout-ms must be > 0, was $resetTimeoutMillis"
        }
        require(firstCommandTimeoutMillis > 0L) {
            "tpms.obd.first-command-timeout-ms must be > 0, was $firstCommandTimeoutMillis"
        }
        require(interCommandDelayMillis >= 0L) {
            "tpms.obd.inter-command-delay-ms must be >= 0, was $interCommandDelayMillis"
        }
        require(transientRetryDelayMillis >= 0L) {
            "tpms.obd.transient-retry-delay-ms must be >= 0, was $transientRetryDelayMillis"
        }
        require(maxTransientRetries >= 0) {
            "tpms.obd.max-transient-retries must be >= 0, was $maxTransientRetries"
        }
        require(maxTransientHoldPolls >= 0) {
            "tpms.obd.max-transient-hold-polls must be >= 0, was $maxTransientHoldPolls"
        }
    }
}

data class LoggingConfig(
    val debugEnabled: Boolean,
    val maskMacOnExport: Boolean,
    val retentionDefaultDays: Int,
    val retentionMinDays: Int,
    val retentionMaxDays: Int,
    val retentionPresetsDays: List<Int>,
    val maxUiEntries: Int,
    val maxFileBytes: Long,
    val maxTotalBytes: Long,
) {
    init {
        require(retentionMinDays >= 1) {
            "tpms.logging.retention-min-days must be >= 1, was $retentionMinDays"
        }
        require(retentionMaxDays >= retentionMinDays) {
            "tpms.logging.retention-max-days ($retentionMaxDays) must be >= retention-min-days ($retentionMinDays)"
        }
        require(retentionDefaultDays in retentionMinDays..retentionMaxDays) {
            "tpms.logging.retention-default-days ($retentionDefaultDays) must be in $retentionMinDays..$retentionMaxDays"
        }
        require(retentionPresetsDays.isNotEmpty()) {
            "tpms.logging.retention-presets-days must not be empty"
        }
        require(retentionPresetsDays.all { it in retentionMinDays..retentionMaxDays }) {
            "tpms.logging.retention-presets-days ($retentionPresetsDays) must all be in $retentionMinDays..$retentionMaxDays"
        }
        require(maxUiEntries > 0) { "tpms.logging.max-ui-entries must be > 0, was $maxUiEntries" }
        require(maxFileBytes > 0L) { "tpms.logging.max-file-bytes must be > 0, was $maxFileBytes" }
        require(maxTotalBytes >= maxFileBytes) {
            "tpms.logging.max-total-bytes ($maxTotalBytes) must be >= max-file-bytes ($maxFileBytes)"
        }
    }
}

data class LifecycleConfig(
    val shutdownTimeoutMillis: Long,
) {
    init {
        require(shutdownTimeoutMillis > 0L) {
            "tpms.lifecycle.shutdown-timeout-ms must be > 0, was $shutdownTimeoutMillis"
        }
    }
}

data class AppProperties(
    val polling: PollingConfig,
    val display: DisplayConfig,
    val dashboard: DashboardConfig,
    val thresholds: ThresholdsConfig,
    val obd: ObdConfig,
    val logging: LoggingConfig,
    val lifecycle: LifecycleConfig,
)

/**
 * Typed application defaults loaded from `application.properties` on the classpath.
 */
object AppConfig {
    const val RESOURCE_PATH: String = "/application.properties"

    val current: AppProperties by lazy { loadFromResource(RESOURCE_PATH) }

    val polling: PollingConfig get() = current.polling
    val display: DisplayConfig get() = current.display
    val dashboard: DashboardConfig get() = current.dashboard
    val thresholds: ThresholdsConfig get() = current.thresholds
    val obd: ObdConfig get() = current.obd
    val logging: LoggingConfig get() = current.logging
    val lifecycle: LifecycleConfig get() = current.lifecycle

    fun loadFromResource(resourcePath: String = RESOURCE_PATH): AppProperties {
        val withLeadingSlash = if (resourcePath.startsWith('/')) resourcePath else "/$resourcePath"
        val withoutLeadingSlash = withLeadingSlash.removePrefix("/")
        val stream = AppConfig::class.java.getResourceAsStream(withLeadingSlash)
            ?: AppConfig::class.java.classLoader?.getResourceAsStream(withoutLeadingSlash)
            ?: error("Missing configuration resource: $withLeadingSlash")

        val properties = Properties()
        stream.use { input ->
            InputStreamReader(input, Charsets.UTF_8).use { reader ->
                properties.load(reader)
            }
        }
        return load(properties)
    }

    fun load(properties: Properties): AppProperties = AppProperties(
        polling = PollingConfig(
            defaultMillis = properties.requireLong("tpms.polling.default-ms"),
            minMillis = properties.requireLong("tpms.polling.min-ms"),
            maxMillis = properties.requireLong("tpms.polling.max-ms"),
            presetsMillis = properties.requireLongList("tpms.polling.presets-ms"),
        ),
        display = DisplayConfig(
            defaultUnit = properties.requirePressureUnit("tpms.display.default-unit"),
            keepScreenOnWhenConnected = properties.requireBoolean("tpms.display.keep-screen-on-when-connected"),
            autoConnectLastAdapter = properties.requireBoolean("tpms.display.auto-connect-last-adapter"),
        ),
        dashboard = DashboardConfig(
            minStaleAfterMillis = properties.requireLong("tpms.dashboard.min-stale-after-ms"),
            stalePollingMultiplier = properties.requireInt("tpms.dashboard.stale-polling-multiplier"),
        ),
        thresholds = ThresholdsConfig(
            lowBar = properties.requireDouble("tpms.thresholds.low-bar"),
            warningLowBar = properties.requireDouble("tpms.thresholds.warning-low-bar"),
            highBar = properties.requireDouble("tpms.thresholds.high-bar"),
        ),
        obd = ObdConfig(
            header = properties.requireString("tpms.obd.header").uppercase(Locale.US),
            protocolCommand = properties.requireString("tpms.obd.protocol-command").uppercase(Locale.US),
            defaultAdapterBanner = properties.requireString("tpms.obd.default-adapter-banner"),
            commandTimeoutMillis = properties.requireLong("tpms.obd.command-timeout-ms"),
            resetTimeoutMillis = properties.requireLong("tpms.obd.reset-timeout-ms"),
            firstCommandTimeoutMillis = properties.requireLong("tpms.obd.first-command-timeout-ms"),
            interCommandDelayMillis = properties.requireLong("tpms.obd.inter-command-delay-ms"),
            transientRetryDelayMillis = properties.requireLong("tpms.obd.transient-retry-delay-ms"),
            maxTransientRetries = properties.requireInt("tpms.obd.max-transient-retries"),
            maxTransientHoldPolls = properties.requireInt("tpms.obd.max-transient-hold-polls"),
        ),
        logging = LoggingConfig(
            debugEnabled = properties.requireBoolean("tpms.logging.debug-enabled"),
            maskMacOnExport = properties.requireBoolean("tpms.logging.mask-mac-on-export"),
            retentionDefaultDays = properties.requireInt("tpms.logging.retention-default-days"),
            retentionMinDays = properties.requireInt("tpms.logging.retention-min-days"),
            retentionMaxDays = properties.requireInt("tpms.logging.retention-max-days"),
            retentionPresetsDays = properties.requireIntList("tpms.logging.retention-presets-days"),
            maxUiEntries = properties.requireInt("tpms.logging.max-ui-entries"),
            maxFileBytes = properties.requireLong("tpms.logging.max-file-bytes"),
            maxTotalBytes = properties.requireLong("tpms.logging.max-total-bytes"),
        ),
        lifecycle = LifecycleConfig(
            shutdownTimeoutMillis = properties.requireLong("tpms.lifecycle.shutdown-timeout-ms"),
        ),
    )

    private fun Properties.requireString(key: String): String {
        val raw = getProperty(key) ?: error("Missing required property: $key")
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Property '$key' must not be blank" }
        return trimmed
    }

    private fun Properties.requireInt(key: String): Int {
        val raw = requireString(key)
        return raw.toIntOrNull()
            ?: throw IllegalArgumentException("Property '$key' must be an integer, was '$raw'")
    }

    private fun Properties.requireLong(key: String): Long {
        val raw = requireString(key)
        return raw.toLongOrNull()
            ?: throw IllegalArgumentException("Property '$key' must be a long, was '$raw'")
    }

    private fun Properties.requireDouble(key: String): Double {
        val raw = requireString(key)
        return raw.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: throw IllegalArgumentException("Property '$key' must be a finite number, was '$raw'")
    }

    private fun Properties.requireBoolean(key: String): Boolean {
        return when (val normalized = requireString(key).lowercase(Locale.US)) {
            "true" -> true
            "false" -> false
            else -> throw IllegalArgumentException(
                "Property '$key' must be 'true' or 'false', was '$normalized'",
            )
        }
    }

    private fun Properties.requireLongList(key: String): List<Long> {
        val tokens = requireString(key).split(',').map { it.trim() }.filter { it.isNotEmpty() }
        require(tokens.isNotEmpty()) { "Property '$key' must contain at least one value" }
        return tokens.map { token ->
            token.toLongOrNull()
                ?: throw IllegalArgumentException("Property '$key' contains invalid long '$token'")
        }
    }

    private fun Properties.requireIntList(key: String): List<Int> {
        val tokens = requireString(key).split(',').map { it.trim() }.filter { it.isNotEmpty() }
        require(tokens.isNotEmpty()) { "Property '$key' must contain at least one value" }
        return tokens.map { token ->
            token.toIntOrNull()
                ?: throw IllegalArgumentException("Property '$key' contains invalid integer '$token'")
        }
    }

    private fun Properties.requirePressureUnit(key: String): PressureUnit {
        val normalized = requireString(key).uppercase(Locale.US)
        return PressureUnit.entries.firstOrNull { it.name == normalized }
            ?: throw IllegalArgumentException(
                "Property '$key' must be one of ${PressureUnit.entries.map { it.name }}, was '$normalized'",
            )
    }
}
