package io.github.dergachovda.focus3tpms.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.ui.TpmsSettings

@Composable
fun SettingsScreen(
    settings: TpmsSettings,
    onUnitSelected: (PressureUnit) -> Unit,
    onPollingIntervalSelected: (Long) -> Unit,
    onThresholdsSaved: (lowBar: Double, warningLowBar: Double, highBar: Double) -> Unit,
    onObdConfigSaved: (header: String, protocol: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lowBarInput by remember(settings.thresholds.lowBar) {
        mutableStateOf(settings.thresholds.lowBar.toString())
    }
    var warnBarInput by remember(settings.thresholds.warningLowBar) {
        mutableStateOf(settings.thresholds.warningLowBar.toString())
    }
    var highBarInput by remember(settings.thresholds.highBar) {
        mutableStateOf(settings.thresholds.highBar.toString())
    }
    var headerInput by remember(settings.obdHeader) { mutableStateOf(settings.obdHeader) }
    var protocolInput by remember(settings.protocolCommand) { mutableStateOf(settings.protocolCommand) }

    Column(
        modifier = modifier
            .fillMaxSize()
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1_000L to "1s", 2_000L to "2s", 3_000L to "3s", 5_000L to "5s").forEach { (ms, label) ->
                        FilterChip(
                            selected = settings.pollingIntervalMillis == ms,
                            onClick = { onPollingIntervalSelected(ms) },
                            label = { Text(label) },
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
                    text = "Pressure Thresholds (BAR)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lowBarInput,
                        onValueChange = { lowBarInput = it },
                        label = { Text("Low") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = warnBarInput,
                        onValueChange = { warnBarInput = it },
                        label = { Text("Warn") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = highBarInput,
                        onValueChange = { highBarInput = it },
                        label = { Text("High") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        val low = lowBarInput.toDoubleOrNull() ?: return@Button
                        val warn = warnBarInput.toDoubleOrNull() ?: return@Button
                        val high = highBarInput.toDoubleOrNull() ?: return@Button
                        onThresholdsSaved(low, warn, high)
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
                    text = "Ford Focus 3 defaults: Header 726, Protocol ATSP0 (or ATSP6 for 11-bit 500 kbps CAN). Reconnect after changing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = headerInput,
                        onValueChange = { headerInput = it },
                        label = { Text("OBD Header") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = protocolInput,
                        onValueChange = { protocolInput = it },
                        label = { Text("Protocol Cmd") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(onClick = { onObdConfigSaved(headerInput, protocolInput) }) {
                    Text("Save OBD Settings")
                }
            }
        }
    }
}
