package io.github.dergachovda.focus3tpms.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.dergachovda.focus3tpms.BuildConfig
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.ui.TpmsSettings
import io.github.dergachovda.focus3tpms.update.UpdateRelease
import io.github.dergachovda.focus3tpms.update.UpdateState
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

internal fun parseDecimalInput(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

internal fun formatThresholdForUnit(barValue: Double, unit: PressureUnit): String {
    val converted = unit.fromBar(barValue)
    return when (unit) {
        PressureUnit.BAR, PressureUnit.PSI -> String.format(Locale.US, "%.2f", converted)
        PressureUnit.KPA -> String.format(Locale.US, "%.0f", converted)
    }
}

internal data class ThresholdValidationResult(
    val thresholdsBar: PressureThresholds? = null,
    val lowError: String? = null,
    val warnError: String? = null,
    val highError: String? = null,
)

internal fun validateThresholdsInput(
    lowInput: String,
    warnInput: String,
    highInput: String,
    unit: PressureUnit,
): ThresholdValidationResult {
    val low = parseDecimalInput(lowInput)
    val warn = parseDecimalInput(warnInput)
    val high = parseDecimalInput(highInput)

    var lowError: String? = when {
        low == null -> "Enter a number"
        low <= 0.0 -> "Must be > 0"
        else -> null
    }
    var warnError: String? = when {
        warn == null -> "Enter a number"
        warn <= 0.0 -> "Must be > 0"
        else -> null
    }
    var highError: String? = when {
        high == null -> "Enter a number"
        high <= 0.0 -> "Must be > 0"
        else -> null
    }

    if (lowError == null && warnError == null && warn!! < low!!) {
        warnError = "Must be >= Low"
    }
    if (warnError == null && highError == null && high!! <= warn!!) {
        highError = "Must be > Warn"
    }

    if (lowError != null || warnError != null || highError != null) {
        return ThresholdValidationResult(
            lowError = lowError,
            warnError = warnError,
            highError = highError,
        )
    }

    val thresholdsBar = runCatching {
        PressureThresholds(
            lowBar = unit.toBar(low!!),
            warningLowBar = unit.toBar(warn!!),
            highBar = unit.toBar(high!!),
        )
    }.getOrNull()

    return if (thresholdsBar != null) {
        ThresholdValidationResult(thresholdsBar = thresholdsBar)
    } else {
        ThresholdValidationResult(
            lowError = "Invalid",
            warnError = "Invalid",
            highError = "Invalid",
        )
    }
}

internal data class ObdConfigValidationResult(
    val header: String? = null,
    val protocol: String? = null,
    val headerError: String? = null,
    val protocolError: String? = null,
)

internal fun validateObdConfigInput(
    headerInput: String,
    protocolInput: String,
): ObdConfigValidationResult {
    val cleanHeader = headerInput.trim().uppercase()
    val cleanProtocol = protocolInput.trim().uppercase()
    val headerError = if (cleanHeader.isEmpty()) "Header required" else null
    val protocolError = if (cleanProtocol.isEmpty()) "Protocol required" else null

    return if (headerError == null && protocolError == null) {
        ObdConfigValidationResult(header = cleanHeader, protocol = cleanProtocol)
    } else {
        ObdConfigValidationResult(headerError = headerError, protocolError = protocolError)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: TpmsSettings,
    isConnected: Boolean = false,
    logStoreStats: LogStoreStats = LogStoreStats(),
    updateSupported: Boolean = false,
    updateState: UpdateState = UpdateState.Idle,
    onUnitSelected: (PressureUnit) -> Unit,
    onPollingIntervalSelected: (Long) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    onAutoConnectLastAdapterChanged: (Boolean) -> Unit = {},
    onThresholdsSaved: (lowBar: Double, warningLowBar: Double, highBar: Double) -> Unit,
    onObdConfigSaved: (header: String, protocol: String) -> Unit,
    onObdConfigSaveAndReconnect: (header: String, protocol: String) -> Unit = { header, protocol ->
        onObdConfigSaved(header, protocol)
    },
    onDebugLoggingChanged: (Boolean) -> Unit = {},
    onLogRetentionDaysSelected: (Int) -> Unit = {},
    onMaskMacOnExportChanged: (Boolean) -> Unit = {},
    onCheckUpdatesOnLaunchChanged: (Boolean) -> Unit = {},
    onIncludePreReleasesChanged: (Boolean) -> Unit = {},
    onClearStoredLogs: () -> Unit = {},
    onExportLogsZip: suspend () -> File? = { null },
    onCheckForUpdates: (Boolean) -> Unit = {},
    onDownloadAndInstallUpdate: (UpdateRelease) -> Unit = {},
    onInstallReadyUpdate: () -> Unit = {},
    onOpenInstallPermissionSettings: () -> Unit = {},
    onOpenUpdateInBrowser: (String) -> Unit = {},
    onResetDefaults: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var lowInput by remember(settings.unit, settings.thresholds.lowBar) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.lowBar, settings.unit))
    }
    var warnInput by remember(settings.unit, settings.thresholds.warningLowBar) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.warningLowBar, settings.unit))
    }
    var highInput by remember(settings.unit, settings.thresholds.highBar) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.highBar, settings.unit))
    }
    var lowError by remember(settings.unit, settings.thresholds) { mutableStateOf<String?>(null) }
    var warnError by remember(settings.unit, settings.thresholds) { mutableStateOf<String?>(null) }
    var highError by remember(settings.unit, settings.thresholds) { mutableStateOf<String?>(null) }

    var headerInput by remember(settings.obdHeader) { mutableStateOf(settings.obdHeader) }
    var protocolInput by remember(settings.protocolCommand) { mutableStateOf(settings.protocolCommand) }
    var headerError by remember(settings.obdHeader) { mutableStateOf<String?>(null) }
    var protocolError by remember(settings.protocolCommand) { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val obdConfigChanged = headerInput.trim().uppercase() != settings.obdHeader ||
        protocolInput.trim().uppercase() != settings.protocolCommand

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Display Units",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PressureUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = settings.unit == unit,
                                onClick = { onUnitSelected(unit) },
                                label = { Text(unit.label) },
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Polling Interval",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TpmsSettings.POLLING_INTERVAL_PRESETS_MS.forEach { ms ->
                            FilterChip(
                                selected = settings.pollingIntervalMillis == ms,
                                onClick = { onPollingIntervalSelected(ms) },
                                label = { Text("${ms / 1_000L}s") },
                            )
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Keep Screen On",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Prevent screen sleep while connected to OBD-II",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.keepScreenOnWhenConnected,
                        onCheckedChange = onKeepScreenOnChanged,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Auto-connect to last adapter on launch",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = settings.lastAdapterName?.let {
                                "Automatically connect to $it when the app opens"
                            } ?: "Automatically connect to the last used OBD-II adapter when the app opens",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.autoConnectLastAdapter,
                        onCheckedChange = onAutoConnectLastAdapterChanged,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Pressure Thresholds (${settings.unit.label})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lowInput,
                            onValueChange = {
                                lowInput = it
                                lowError = null
                                warnError = null
                            },
                            label = { Text("Low") },
                            isError = lowError != null,
                            supportingText = lowError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = warnInput,
                            onValueChange = {
                                warnInput = it
                                warnError = null
                                highError = null
                            },
                            label = { Text("Warn") },
                            isError = warnError != null,
                            supportingText = warnError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = highInput,
                            onValueChange = {
                                highInput = it
                                highError = null
                            },
                            label = { Text("High") },
                            isError = highError != null,
                            supportingText = highError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Button(
                        onClick = {
                            val result = validateThresholdsInput(
                                lowInput = lowInput,
                                warnInput = warnInput,
                                highInput = highInput,
                                unit = settings.unit,
                            )
                            lowError = result.lowError
                            warnError = result.warnError
                            highError = result.highError
                            val valid = result.thresholdsBar ?: return@Button
                            onThresholdsSaved(valid.lowBar, valid.warningLowBar, valid.highBar)
                            showMessage("Thresholds saved")
                        },
                    ) {
                        Text("Save Thresholds")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "OBD-II / BCM Override",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Ford Focus 3 defaults: Header ${AppConfig.obd.header}, Protocol ${AppConfig.obd.protocolCommand} (or ATSP6 for 11-bit 500 kbps CAN). Reconnect after changing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = headerInput,
                            onValueChange = {
                                headerInput = it
                                headerError = null
                            },
                            label = { Text("OBD Header") },
                            isError = headerError != null,
                            supportingText = headerError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = protocolInput,
                            onValueChange = {
                                protocolInput = it
                                protocolError = null
                            },
                            label = { Text("Protocol Cmd") },
                            isError = protocolError != null,
                            supportingText = protocolError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val result = validateObdConfigInput(headerInput, protocolInput)
                                headerError = result.headerError
                                protocolError = result.protocolError
                                val header = result.header ?: return@Button
                                val protocol = result.protocol ?: return@Button
                                onObdConfigSaved(header, protocol)
                                showMessage("OBD settings saved")
                            },
                        ) {
                            Text("Save OBD Settings")
                        }
                        if (isConnected && obdConfigChanged) {
                            OutlinedButton(
                                onClick = {
                                    val result = validateObdConfigInput(headerInput, protocolInput)
                                    headerError = result.headerError
                                    protocolError = result.protocolError
                                    val header = result.header ?: return@OutlinedButton
                                    val protocol = result.protocol ?: return@OutlinedButton
                                    onObdConfigSaveAndReconnect(header, protocol)
                                    showMessage("OBD settings saved & reconnecting")
                                },
                            ) {
                                Text("Save & Reconnect")
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    lowError = null
                    warnError = null
                    highError = null
                    headerError = null
                    protocolError = null
                    onResetDefaults()
                    showMessage("Settings reset to defaults")
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Reset to Defaults")
            }

            if (updateSupported) {
                AppUpdatesCard(
                    checkUpdatesOnLaunch = settings.checkUpdatesOnLaunch,
                    includePreReleases = settings.includePreReleases,
                    updateState = updateState,
                    onCheckUpdatesOnLaunchChange = onCheckUpdatesOnLaunchChanged,
                    onIncludePreReleasesChange = onIncludePreReleasesChanged,
                    onCheckNow = { onCheckForUpdates(settings.includePreReleases) },
                    onDownloadAndInstall = onDownloadAndInstallUpdate,
                    onInstallReady = onInstallReadyUpdate,
                    onOpenPermissionSettings = onOpenInstallPermissionSettings,
                    onOpenInBrowser = onOpenUpdateInBrowser,
                )
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Developer & Diagnostics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Debug Mode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Record raw TX/RX OBD frames in addition to INFO and ERROR events",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.debugLoggingEnabled,
                            onCheckedChange = onDebugLoggingChanged,
                        )
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Log Retention",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppConfig.logging.retentionPresetsDays.forEach { days ->
                                FilterChip(
                                    selected = settings.logRetentionDays == days,
                                    onClick = { onLogRetentionDaysSelected(days) },
                                    label = { Text("${days}d") },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Mask MAC Addresses on Export",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Redact Bluetooth MAC addresses before sharing log archives",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.maskMacOnExport,
                            onCheckedChange = onMaskMacOnExportChanged,
                        )
                    }

                    HorizontalDivider()

                    val fileWord = if (logStoreStats.fileCount == 1) "file" else "files"
                    val sizeKb = String.format(Locale.US, "%.1f", logStoreStats.totalBytes / 1024.0)
                    Text(
                        text = "Stored logs: ${logStoreStats.fileCount} $fileWord, $sizeKb KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onClearStoredLogs()
                                showMessage("Stored logs cleared")
                            },
                            enabled = logStoreStats.fileCount > 0,
                        ) {
                            Text("Clear Stored Logs")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val zipFile = onExportLogsZip()
                                    if (zipFile == null) {
                                        showMessage("No stored logs to export")
                                        return@launch
                                    }
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        zipFile,
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/zip"
                                        putExtra(Intent.EXTRA_EMAIL, arrayOf("dergachovda@gmail.com"))
                                        putExtra(Intent.EXTRA_SUBJECT, "Focus 3 TPMS Diagnostic Logs")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Attached are local Focus 3 TPMS diagnostic logs.",
                                        )
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(intent, "Send Logs to Dev Team"),
                                        )
                                    }.onFailure {
                                        showMessage("No email or share app available")
                                    }
                                }
                            },
                            enabled = logStoreStats.fileCount > 0,
                        ) {
                            Text("Send Logs to Dev Team")
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun AppUpdatesCard(
    checkUpdatesOnLaunch: Boolean,
    includePreReleases: Boolean,
    updateState: UpdateState,
    onCheckUpdatesOnLaunchChange: (Boolean) -> Unit,
    onIncludePreReleasesChange: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: (UpdateRelease) -> Unit,
    onInstallReady: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "App Updates",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Current version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Check for updates on launch",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Opt-in check against GitHub Releases at startup",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = checkUpdatesOnLaunch,
                    onCheckedChange = onCheckUpdatesOnLaunchChange,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include pre-releases (rc / dev)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Receive release candidates and dev builds",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = includePreReleases,
                    onCheckedChange = onIncludePreReleasesChange,
                )
            }

            val isBusy = updateState is UpdateState.Checking ||
                updateState is UpdateState.Downloading ||
                updateState is UpdateState.Verifying

            Button(
                onClick = onCheckNow,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (updateState is UpdateState.Checking) "Checking..." else "Check for Updates")
            }

            when (updateState) {
                UpdateState.Idle,
                UpdateState.Checking,
                -> Unit

                is UpdateState.UpToDate -> {
                    Text(
                        text = "You are up to date (v${updateState.currentVersion}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                is UpdateState.Available -> {
                    val release = updateState.release
                    Text(
                        text = "Update available: ${release.tagName}" +
                            if (release.isPreRelease) " (Pre-release)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (release.releaseNotes.isNotBlank()) {
                        Text(
                            text = release.releaseNotes.take(400),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onDownloadAndInstall(release) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Download & Install")
                        }
                        OutlinedButton(
                            onClick = { onOpenInBrowser(release.htmlUrl) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open on GitHub")
                        }
                    }
                }

                is UpdateState.Downloading -> {
                    val progressText = if (updateState.totalBytes != null && updateState.totalBytes > 0L) {
                        val pct = ((updateState.bytesDownloaded * 100L) / updateState.totalBytes).coerceIn(0L, 100L)
                        "Downloading ${updateState.release.tagName}: $pct%"
                    } else {
                        val kb = updateState.bytesDownloaded / 1024L
                        "Downloading ${updateState.release.tagName}: ${kb} KB"
                    }
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is UpdateState.Verifying -> {
                    Text(
                        text = "Verifying SHA-256 checksum...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is UpdateState.NeedsInstallPermission -> {
                    Text(
                        text = "Allow installing unknown apps for Focus 3 TPMS to continue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onOpenPermissionSettings,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Allow Installs")
                        }
                        OutlinedButton(
                            onClick = { onOpenInBrowser(updateState.release.htmlUrl) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open on GitHub")
                        }
                    }
                }

                is UpdateState.ReadyToInstall -> {
                    Text(
                        text = "${updateState.release.tagName} verified (SHA-256 OK) and ready to install.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Button(
                        onClick = onInstallReady,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Install Update")
                    }
                }

                is UpdateState.Error -> {
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    updateState.releaseUrl?.let { url ->
                        OutlinedButton(
                            onClick = { onOpenInBrowser(url) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open Release in Browser")
                        }
                    }
                }
            }
        }
    }
}
