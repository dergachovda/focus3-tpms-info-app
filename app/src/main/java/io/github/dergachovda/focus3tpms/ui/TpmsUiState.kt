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

data class TpmsSettings(
    val unit: PressureUnit = AppConfig.display.defaultUnit,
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
