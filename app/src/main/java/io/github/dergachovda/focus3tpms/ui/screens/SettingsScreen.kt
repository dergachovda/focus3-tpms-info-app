package io.github.dergachovda.focus3tpms.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.ui.CarSilhouetteColor
import io.github.dergachovda.focus3tpms.ui.DashboardBackgroundStyle
import io.github.dergachovda.focus3tpms.ui.PressureTextSize
import io.github.dergachovda.focus3tpms.ui.TpmsSettings
import io.github.dergachovda.focus3tpms.ui.components.DashboardAppearancePreview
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
    onUnitSelected: (PressureUnit) -> Unit,
    onPressureTextSizeSelected: (PressureTextSize) -> Unit = {},
    onDashboardBackgroundSelected: (DashboardBackgroundStyle) -> Unit = {},
    onCarColorSelected: (CarSilhouetteColor) -> Unit = {},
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
    onClearStoredLogs: () -> Unit = {},
    onExportLogsZip: suspend () -> File? = { null },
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Dashboard Appearance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    DashboardAppearancePreview(
                        backgroundStyle = settings.dashboardBackground,
                        carColor = settings.carColor,
                        pressureTextSize = settings.pressureTextSize,
                        unit = settings.unit,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Pressure Text Size",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PressureTextSize.entries.forEach { size ->
                                FilterChip(
                                    selected = settings.pressureTextSize == size,
                                    onClick = { onPressureTextSizeSelected(size) },
                                    label = { Text(size.label) },
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Dashboard Background",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardBackgroundStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = settings.dashboardBackground == style,
                                    onClick = { onDashboardBackgroundSelected(style) },
                                    leadingIcon = {
                                        ColorSwatchDot(Color(style.swatchHex))
                                    },
                                    label = { Text(style.label) },
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Car Silhouette Color",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CarSilhouetteColor.entries.forEach { colorOption ->
                                FilterChip(
                                    selected = settings.carColor == colorOption,
                                    onClick = { onCarColorSelected(colorOption) },
                                    leadingIcon = {
                                        ColorSwatchDot(Color(colorOption.swatchHex))
                                    },
                                    label = { Text(colorOption.label) },
                                )
                            }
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
private fun ColorSwatchDot(color: Color) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), CircleShape),
    )
}
