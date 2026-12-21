package io.github.dergachovda.focus3tpms.ui

import io.github.dergachovda.focus3tpms.domain.ObdLogEntry
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.TpmsSnapshot
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.obd.Elm327Client
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig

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
    val unit: PressureUnit = PressureUnit.BAR,
    val thresholds: PressureThresholds = PressureThresholds(),
    val pollingIntervalMillis: Long = 2_000L,
    val obdHeader: String = Focus3TpmsConfig.OBD_HEADER,
    val protocolCommand: String = Elm327Client.DEFAULT_PROTOCOL_COMMAND,
    val keepScreenOnWhenConnected: Boolean = true,
    val lastAdapterAddress: String? = null,
    val lastAdapterName: String? = null,
    val autoConnectLastAdapter: Boolean = false,
    val debugLoggingEnabled: Boolean = false,
    val logRetentionDays: Int = 7,
    val maskMacOnExport: Boolean = true,
)

data class TpmsUiState(
    val activeTab: AppTab = AppTab.DASHBOARD,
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
)
