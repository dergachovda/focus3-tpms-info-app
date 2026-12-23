package io.github.dergachovda.focus3tpms.data

import android.content.Context
import android.content.SharedPreferences
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.ui.CarSilhouetteColor
import io.github.dergachovda.focus3tpms.ui.DashboardBackgroundStyle
import io.github.dergachovda.focus3tpms.ui.PressureTextSize
import io.github.dergachovda.focus3tpms.ui.TpmsSettings

interface SettingsRepository {
    fun load(): TpmsSettings
    fun save(settings: TpmsSettings)
}

class InMemorySettingsRepository(
    initialSettings: TpmsSettings = TpmsSettings(),
) : SettingsRepository {
    private var stored: TpmsSettings = initialSettings

    override fun load(): TpmsSettings = stored

    override fun save(settings: TpmsSettings) {
        stored = settings
    }
}

class SharedPreferencesSettingsRepository(
    context: Context,
) : SettingsRepository {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override fun load(): TpmsSettings {
        val defaults = TpmsSettings()
        val unitName = prefs.getString(KEY_UNIT, defaults.unit.name)
        val unit = PressureUnit.entries.firstOrNull { it.name == unitName } ?: defaults.unit

        val pressureTextSizeName = prefs.getString(KEY_PRESSURE_TEXT_SIZE, defaults.pressureTextSize.name)
        val pressureTextSize = PressureTextSize.entries.firstOrNull { it.name == pressureTextSizeName }
            ?: defaults.pressureTextSize

        val backgroundName = prefs.getString(KEY_DASHBOARD_BACKGROUND, defaults.dashboardBackground.name)
        val dashboardBackground = DashboardBackgroundStyle.entries.firstOrNull { it.name == backgroundName }
            ?: defaults.dashboardBackground

        val carColorName = prefs.getString(KEY_CAR_COLOR, defaults.carColor.name)
        val carColor = CarSilhouetteColor.entries.firstOrNull { it.name == carColorName }
            ?: defaults.carColor

        val pollingIntervalMillis = TpmsSettings.clampPollingInterval(
            prefs.getLong(KEY_POLLING_INTERVAL_MS, defaults.pollingIntervalMillis),
        )

        val thresholds = loadThresholds(defaults.thresholds)

        val obdHeader = prefs.getString(KEY_OBD_HEADER, defaults.obdHeader)
            ?.trim()
            ?.uppercase()
            ?.ifEmpty { Focus3TpmsConfig.OBD_HEADER }
            ?: defaults.obdHeader

        val protocolCommand = prefs.getString(KEY_PROTOCOL_COMMAND, defaults.protocolCommand)
            ?.trim()
            ?.uppercase()
            ?.ifEmpty { Elm327Client.DEFAULT_PROTOCOL_COMMAND }
            ?: defaults.protocolCommand

        val keepScreenOnWhenConnected = prefs.getBoolean(
            KEY_KEEP_SCREEN_ON_WHEN_CONNECTED,
            defaults.keepScreenOnWhenConnected,
        )

        val lastAdapterAddress = prefs.getString(KEY_LAST_ADAPTER_ADDRESS, null)
            ?.trim()
            ?.ifEmpty { null }

        val lastAdapterName = prefs.getString(KEY_LAST_ADAPTER_NAME, null)
            ?.trim()
            ?.ifEmpty { null }

        val autoConnectLastAdapter = prefs.getBoolean(
            KEY_AUTO_CONNECT_LAST_ADAPTER,
            defaults.autoConnectLastAdapter,
        )

        val debugLoggingEnabled = prefs.getBoolean(
            KEY_DEBUG_LOGGING_ENABLED,
            defaults.debugLoggingEnabled,
        )

        val logRetentionDays = prefs
            .getInt(KEY_LOG_RETENTION_DAYS, defaults.logRetentionDays)
            .coerceIn(AppConfig.logging.retentionMinDays, AppConfig.logging.retentionMaxDays)

        val maskMacOnExport = prefs.getBoolean(
            KEY_MASK_MAC_ON_EXPORT,
            defaults.maskMacOnExport,
        )

        val checkUpdatesOnLaunch = prefs.getBoolean(
            KEY_CHECK_UPDATES_ON_LAUNCH,
            defaults.checkUpdatesOnLaunch,
        )

        val includePreReleases = prefs.getBoolean(
            KEY_INCLUDE_PRE_RELEASES,
            defaults.includePreReleases,
        )

        return TpmsSettings(
            unit = unit,
            pressureTextSize = pressureTextSize,
            dashboardBackground = dashboardBackground,
            carColor = carColor,
            thresholds = thresholds,
            pollingIntervalMillis = pollingIntervalMillis,
            obdHeader = obdHeader,
            protocolCommand = protocolCommand,
            keepScreenOnWhenConnected = keepScreenOnWhenConnected,
            lastAdapterAddress = lastAdapterAddress,
            lastAdapterName = lastAdapterName,
            autoConnectLastAdapter = autoConnectLastAdapter,
            debugLoggingEnabled = debugLoggingEnabled,
            logRetentionDays = logRetentionDays,
            maskMacOnExport = maskMacOnExport,
            checkUpdatesOnLaunch = checkUpdatesOnLaunch,
            includePreReleases = includePreReleases,
        )
    }

    override fun save(settings: TpmsSettings) {
        prefs.edit()
            .putString(KEY_UNIT, settings.unit.name)
            .putString(KEY_PRESSURE_TEXT_SIZE, settings.pressureTextSize.name)
            .putString(KEY_DASHBOARD_BACKGROUND, settings.dashboardBackground.name)
            .putString(KEY_CAR_COLOR, settings.carColor.name)
            .putLong(KEY_POLLING_INTERVAL_MS, settings.pollingIntervalMillis)
            .putString(KEY_THRESHOLD_LOW_BAR, settings.thresholds.lowBar.toString())
            .putString(KEY_THRESHOLD_WARN_LOW_BAR, settings.thresholds.warningLowBar.toString())
            .putString(KEY_THRESHOLD_HIGH_BAR, settings.thresholds.highBar.toString())
            .putString(KEY_OBD_HEADER, settings.obdHeader)
            .putString(KEY_PROTOCOL_COMMAND, settings.protocolCommand)
            .putBoolean(KEY_KEEP_SCREEN_ON_WHEN_CONNECTED, settings.keepScreenOnWhenConnected)
            .putString(KEY_LAST_ADAPTER_ADDRESS, settings.lastAdapterAddress)
            .putString(KEY_LAST_ADAPTER_NAME, settings.lastAdapterName)
            .putBoolean(KEY_AUTO_CONNECT_LAST_ADAPTER, settings.autoConnectLastAdapter)
            .putBoolean(KEY_DEBUG_LOGGING_ENABLED, settings.debugLoggingEnabled)
            .putInt(KEY_LOG_RETENTION_DAYS, settings.logRetentionDays)
            .putBoolean(KEY_MASK_MAC_ON_EXPORT, settings.maskMacOnExport)
            .putBoolean(KEY_CHECK_UPDATES_ON_LAUNCH, settings.checkUpdatesOnLaunch)
            .putBoolean(KEY_INCLUDE_PRE_RELEASES, settings.includePreReleases)
            .apply()
    }

    private fun loadThresholds(defaults: PressureThresholds): PressureThresholds {
        val low = prefs.getString(KEY_THRESHOLD_LOW_BAR, null)?.toDoubleOrNull() ?: defaults.lowBar
        val warn = prefs.getString(KEY_THRESHOLD_WARN_LOW_BAR, null)?.toDoubleOrNull() ?: defaults.warningLowBar
        val high = prefs.getString(KEY_THRESHOLD_HIGH_BAR, null)?.toDoubleOrNull() ?: defaults.highBar
        return runCatching {
            PressureThresholds(lowBar = low, warningLowBar = warn, highBar = high)
        }.getOrDefault(defaults)
    }

    companion object {
        const val PREFS_NAME = "focus3_tpms_settings"

        private const val KEY_UNIT = "unit"
        private const val KEY_PRESSURE_TEXT_SIZE = "pressure_text_size"
        private const val KEY_DASHBOARD_BACKGROUND = "dashboard_background"
        private const val KEY_CAR_COLOR = "car_color"
        private const val KEY_POLLING_INTERVAL_MS = "polling_interval_ms"
        private const val KEY_THRESHOLD_LOW_BAR = "threshold_low_bar"
        private const val KEY_THRESHOLD_WARN_LOW_BAR = "threshold_warn_low_bar"
        private const val KEY_THRESHOLD_HIGH_BAR = "threshold_high_bar"
        private const val KEY_OBD_HEADER = "obd_header"
        private const val KEY_PROTOCOL_COMMAND = "protocol_command"
        private const val KEY_KEEP_SCREEN_ON_WHEN_CONNECTED = "keep_screen_on_when_connected"
        private const val KEY_LAST_ADAPTER_ADDRESS = "last_adapter_address"
        private const val KEY_LAST_ADAPTER_NAME = "last_adapter_name"
        private const val KEY_AUTO_CONNECT_LAST_ADAPTER = "auto_connect_last_adapter"
        private const val KEY_DEBUG_LOGGING_ENABLED = "debug_logging_enabled"
        private const val KEY_LOG_RETENTION_DAYS = "log_retention_days"
        private const val KEY_MASK_MAC_ON_EXPORT = "mask_mac_on_export"
        private const val KEY_CHECK_UPDATES_ON_LAUNCH = "check_updates_on_launch"
        private const val KEY_INCLUDE_PRE_RELEASES = "include_pre_releases"
    }
}
