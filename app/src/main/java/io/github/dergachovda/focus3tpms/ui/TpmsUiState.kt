package io.github.dergachovda.focus3tpms.ui

import io.github.dergachovda.focus3tpms.BuildConfig
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig
import io.github.dergachovda.focus3tpms.update.AppUpdater
import io.github.dergachovda.focus3tpms.update.UpdateState

enum class AppTab(val label: String) {
    DASHBOARD("TPMS"),
    ADAPTER("Adapter"),
    LOG("OBD Log"),
    SETTINGS("Settings"),
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

enum class MockScenario(val label: String, val description: String) {
    NORMAL("Normal", "All 4 tires healthy (2.15–2.22 BAR)"),
    LOW_REAR_RIGHT("Low RR", "Rear Right low at 1.75 BAR, LR warning at 2.02 BAR"),
    SLEEPING_SENSOR("Sleeping FR", "Front Right returning NO DATA (sensor asleep)"),
}

data class PairedDeviceUi(
    val name: String,
    val address: String,
)

enum class PressureTextSize(val label: String, val scale: Float) {
    COMPACT("Compact", 0.85f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.2f),
    EXTRA_LARGE("Extra Large", 1.4f),
}

enum class DashboardBackgroundStyle(val label: String, val swatchHex: Long) {
    IPC_BLUE("IPC Blue", 0xFF1446B8),
    PURE_BLACK("Pure Black", 0xFF000000),
    CARBON_GRAPHITE("Graphite", 0xFF1E293B),
    RED_GLOW("Red Glow", 0xFF7F1D1D),
    EMERALD_GLOW("Emerald Glow", 0xFF065F46),
}

enum class CarSilhouetteColor(val label: String, val swatchHex: Long) {
    FROZEN_WHITE("Frozen White", 0xFFF8FAFC),
    MOONDUST_SILVER("Moondust Silver", 0xFFCBD5E1),
    MAGNETIC_GREY("Magnetic Grey", 0xFF64748B),
    PANTHER_BLACK("Panther Black", 0xFF1E293B),
    RACE_RED("Race Red", 0xFFDC2626),
    DEEP_IMPACT_BLUE("Deep Impact Blue", 0xFF2563EB),
    TANGERINE_SCREAM("Tangerine Scream", 0xFFF59E0B),
}

data class TpmsSettings(
    val unit: PressureUnit = AppConfig.display.defaultUnit,
    val pressureTextSize: PressureTextSize = PressureTextSize.STANDARD,
    val dashboardBackground: DashboardBackgroundStyle = DashboardBackgroundStyle.IPC_BLUE,
    val carColor: CarSilhouetteColor = CarSilhouetteColor.FROZEN_WHITE,
    val thresholds: PressureThresholds = PressureThresholds(),
    val pollingIntervalMillis: Long = DEFAULT_POLLING_INTERVAL_MS,
    val obdHeader: String = Focus3TpmsConfig.OBD_HEADER,
    val protocolCommand: String = Elm327Client.DEFAULT_PROTOCOL_COMMAND,
    val keepScreenOnWhenConnected: Boolean = AppConfig.display.keepScreenOnWhenConnected,
    val lastAdapterAddress: String? = null,
    val lastAdapterName: String? = null,
    val autoConnectLastAdapter: Boolean = AppConfig.display.autoConnectLastAdapter,
    val debugLoggingEnabled: Boolean = AppConfig.logging.debugEnabled,
    val logRetentionDays: Int = AppConfig.logging.retentionDefaultDays,
    val maskMacOnExport: Boolean = AppConfig.logging.maskMacOnExport,
    val checkUpdatesOnLaunch: Boolean = false,
    val includePreReleases: Boolean = AppUpdater.isPreReleaseVersionName(BuildConfig.VERSION_NAME),
) {
    companion object {
        val MIN_POLLING_INTERVAL_MS: Long get() = AppConfig.polling.minMillis
        val MAX_POLLING_INTERVAL_MS: Long get() = AppConfig.polling.maxMillis
        val DEFAULT_POLLING_INTERVAL_MS: Long get() = AppConfig.polling.defaultMillis
        val POLLING_INTERVAL_PRESETS_MS: List<Long> get() = AppConfig.polling.presetsMillis

        fun clampPollingInterval(intervalMillis: Long): Long =
            intervalMillis.coerceIn(MIN_POLLING_INTERVAL_MS, MAX_POLLING_INTERVAL_MS)
    }
}

data class TpmsUiState(
    val activeTab: AppTab = AppTab.DASHBOARD,
    val openedFromMenu: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val activeAdapterName: String? = null,
    val activeAdapterAddress: String? = null,
    val lastAdapterName: String? = null,
    val canRetry: Boolean = false,
    val isMockMode: Boolean = false,
    val mockScenario: MockScenario = MockScenario.NORMAL,
    val statusMessage: String = "Select Mock mode or a paired ELM327 adapter",
    val snapshot: TpmsSnapshot = TpmsSnapshot.empty(),
    val settings: TpmsSettings = TpmsSettings(),
    val logs: List<ObdLogEntry> = emptyList(),
    val logStoreStats: LogStoreStats = LogStoreStats(),
    val updateSupported: Boolean = false,
    val updateState: UpdateState = UpdateState.Idle,
)
