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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.dergachovda.focus3tpms.BuildConfig
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.PressureThresholds
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.logging.LogStoreStats
import io.github.dergachovda.focus3tpms.ui.CarSilhouetteColor
import io.github.dergachovda.focus3tpms.ui.DashboardBackgroundStyle
import io.github.dergachovda.focus3tpms.ui.PressureTextSize
import io.github.dergachovda.focus3tpms.ui.TpmsSettings
import io.github.dergachovda.focus3tpms.ui.components.DashboardAppearancePreview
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
    exitRequestCount: Int = 0,
    onApplySettings: (TpmsSettings) -> Unit = {},
    onSaveAndExit: (TpmsSettings) -> Unit = {},
    onCancelAndExit: () -> Unit = {},
    onClearStoredLogs: () -> Unit = {},
    onExportLogsZip: suspend () -> File? = { null },
    onCheckForUpdates: (Boolean) -> Unit = {},
    onDownloadAndInstallUpdate: (UpdateRelease) -> Unit = {},
    onInstallReadyUpdate: () -> Unit = {},
    onOpenInstallPermissionSettings: () -> Unit = {},
    onOpenUpdateInBrowser: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var draftSettings by remember(settings) { mutableStateOf(settings) }

    var lowInput by remember(settings) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.lowBar, settings.unit))
    }
    var warnInput by remember(settings) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.warningLowBar, settings.unit))
    }
    var highInput by remember(settings) {
        mutableStateOf(formatThresholdForUnit(settings.thresholds.highBar, settings.unit))
    }
    var lowError by remember(settings) { mutableStateOf<String?>(null) }
    var warnError by remember(settings) { mutableStateOf<String?>(null) }
    var highError by remember(settings) { mutableStateOf<String?>(null) }

    var headerInput by remember(settings) { mutableStateOf(settings.obdHeader) }
    var protocolInput by remember(settings) { mutableStateOf(settings.protocolCommand) }
    var headerError by remember(settings) { mutableStateOf<String?>(null) }
    var protocolError by remember(settings) { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val thresholdsDirty = lowInput != formatThresholdForUnit(settings.thresholds.lowBar, settings.unit) ||
        warnInput != formatThresholdForUnit(settings.thresholds.warningLowBar, settings.unit) ||
        highInput != formatThresholdForUnit(settings.thresholds.highBar, settings.unit)
    val obdDirty = headerInput.trim().uppercase() != settings.obdHeader ||
        protocolInput.trim().uppercase() != settings.protocolCommand
    val hasUnsavedChanges = draftSettings != settings || thresholdsDirty || obdDirty

    fun buildValidatedSettings(): TpmsSettings? {
        val thresholdResult = validateThresholdsInput(
            lowInput = lowInput,
            warnInput = warnInput,
            highInput = highInput,
            unit = draftSettings.unit,
        )
        lowError = thresholdResult.lowError
        warnError = thresholdResult.warnError
        highError = thresholdResult.highError

        val obdResult = validateObdConfigInput(headerInput, protocolInput)
        headerError = obdResult.headerError
        protocolError = obdResult.protocolError

        val validThresholds = thresholdResult.thresholdsBar
        val validHeader = obdResult.header
        val validProtocol = obdResult.protocol
        if (validThresholds == null || validHeader == null || validProtocol == null) {
            showMessage("Fix highlighted settings errors")
            return null
        }

        return draftSettings.copy(
            thresholds = validThresholds,
            obdHeader = validHeader,
            protocolCommand = validProtocol,
        )
    }

    fun requestCancel() {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onCancelAndExit()
        }
    }

    LaunchedEffect(exitRequestCount) {
        if (exitRequestCount > 0) {
            requestCancel()
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Unsaved Changes") },
            text = { Text("You have unsaved settings changes. Save before leaving?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        buildValidatedSettings()?.let(onSaveAndExit)
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onCancelAndExit()
                        },
                    ) {
                        Text("Discard")
                    }
                    TextButton(onClick = { showDiscardDialog = false }) {
                        Text("Keep Editing")
                    }
                }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                                    selected = draftSettings.unit == unit,
                                    onClick = {
                                        if (draftSettings.unit != unit) {
                                            val currentThresholds = validateThresholdsInput(
                                                lowInput = lowInput,
                                                warnInput = warnInput,
                                                highInput = highInput,
                                                unit = draftSettings.unit,
                                            ).thresholdsBar ?: draftSettings.thresholds
                                            draftSettings = draftSettings.copy(
                                                unit = unit,
                                                thresholds = currentThresholds,
                                            )
                                            lowInput = formatThresholdForUnit(currentThresholds.lowBar, unit)
                                            warnInput = formatThresholdForUnit(currentThresholds.warningLowBar, unit)
                                            highInput = formatThresholdForUnit(currentThresholds.highBar, unit)
                                            lowError = null
                                            warnError = null
                                            highError = null
                                        }
                                    },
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
                            backgroundStyle = draftSettings.dashboardBackground,
                            carColor = draftSettings.carColor,
                            pressureTextSize = draftSettings.pressureTextSize,
                            unit = draftSettings.unit,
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
                                        selected = draftSettings.pressureTextSize == size,
                                        onClick = { draftSettings = draftSettings.copy(pressureTextSize = size) },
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
                                        selected = draftSettings.dashboardBackground == style,
                                        onClick = { draftSettings = draftSettings.copy(dashboardBackground = style) },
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
                                        selected = draftSettings.carColor == colorOption,
                                        onClick = { draftSettings = draftSettings.copy(carColor = colorOption) },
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
                                    selected = draftSettings.pollingIntervalMillis == ms,
                                    onClick = { draftSettings = draftSettings.copy(pollingIntervalMillis = ms) },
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
                            checked = draftSettings.keepScreenOnWhenConnected,
                            onCheckedChange = {
                                draftSettings = draftSettings.copy(keepScreenOnWhenConnected = it)
                            },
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
                                text = draftSettings.lastAdapterName?.let {
                                    "Automatically connect to $it when the app opens"
                                } ?: "Automatically connect to the last used OBD-II adapter when the app opens",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = draftSettings.autoConnectLastAdapter,
                            onCheckedChange = {
                                draftSettings = draftSettings.copy(autoConnectLastAdapter = it)
                            },
                        )
                    }
                }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Pressure Thresholds (${draftSettings.unit.label})",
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
                            text = "Ford Focus 3 defaults: Header ${AppConfig.obd.header}, Protocol ${AppConfig.obd.protocolCommand} (or ATSP6 for 11-bit 500 kbps CAN).${if (isConnected) " Applying or saving changes will reconnect the active session." else ""}",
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
                    }
                }

                OutlinedButton(
                    onClick = {
                        val defaults = TpmsSettings()
                        draftSettings = defaults
                        lowInput = formatThresholdForUnit(defaults.thresholds.lowBar, defaults.unit)
                        warnInput = formatThresholdForUnit(defaults.thresholds.warningLowBar, defaults.unit)
                        highInput = formatThresholdForUnit(defaults.thresholds.highBar, defaults.unit)
                        headerInput = defaults.obdHeader
                        protocolInput = defaults.protocolCommand
                        lowError = null
                        warnError = null
                        highError = null
                        headerError = null
                        protocolError = null
                        showMessage("Defaults staged — tap Apply or Save")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Reset to Defaults")
                }

                if (updateSupported) {
                    AppUpdatesCard(
                        checkUpdatesOnLaunch = draftSettings.checkUpdatesOnLaunch,
                        includePreReleases = draftSettings.includePreReleases,
                        updateState = updateState,
                        onCheckUpdatesOnLaunchChange = {
                            draftSettings = draftSettings.copy(checkUpdatesOnLaunch = it)
                        },
                        onIncludePreReleasesChange = {
                            draftSettings = draftSettings.copy(includePreReleases = it)
                        },
                        onCheckNow = { onCheckForUpdates(draftSettings.includePreReleases) },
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
                                checked = draftSettings.debugLoggingEnabled,
                                onCheckedChange = {
                                    draftSettings = draftSettings.copy(debugLoggingEnabled = it)
                                },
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
                                        selected = draftSettings.logRetentionDays == days,
                                        onClick = {
                                            draftSettings = draftSettings.copy(logRetentionDays = days)
                                        },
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
                                checked = draftSettings.maskMacOnExport,
                                onCheckedChange = {
                                    draftSettings = draftSettings.copy(maskMacOnExport = it)
                                },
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

            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { requestCancel() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    OutlinedButton(
                        onClick = {
                            buildValidatedSettings()?.let { valid ->
                                onApplySettings(valid)
                                showMessage("Settings applied")
                            }
                        },
                        enabled = hasUnsavedChanges,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Apply")
                    }
                    Button(
                        onClick = {
                            buildValidatedSettings()?.let(onSaveAndExit)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp),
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
