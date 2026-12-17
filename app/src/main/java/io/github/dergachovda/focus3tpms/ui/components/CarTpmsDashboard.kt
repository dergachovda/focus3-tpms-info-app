package io.github.dergachovda.focus3tpms.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dergachovda.focus3tpms.domain.PressureStatus
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.ui.ConnectionStatus
import io.github.dergachovda.focus3tpms.ui.TpmsUiState
import java.util.Locale

private val StatusNormalColor = Color(0xFF22C55E)
private val StatusWarningColor = Color(0xFFF59E0B)
private val StatusLowColor = Color(0xFFEF4444)
private val StatusHighColor = Color(0xFFF97316)
private val StatusNoDataColor = Color(0xFF64748B)

fun PressureStatus.displayColor(): Color = when (this) {
    PressureStatus.NORMAL -> StatusNormalColor
    PressureStatus.WARNING -> StatusWarningColor
    PressureStatus.LOW -> StatusLowColor
    PressureStatus.HIGH -> StatusHighColor
    PressureStatus.NO_DATA -> StatusNoDataColor
}

fun PressureStatus.displayLabel(): String = when (this) {
    PressureStatus.NORMAL -> "OK"
    PressureStatus.WARNING -> "WARN"
    PressureStatus.LOW -> "LOW"
    PressureStatus.HIGH -> "HIGH"
    PressureStatus.NO_DATA -> "NO DATA"
}

@Composable
fun CarTpmsDashboard(
    state: TpmsUiState,
    onUnitSelected: (PressureUnit) -> Unit,
    onQuickConnectMock: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenAdapterPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DashboardHeader(
            state = state,
            onUnitSelected = onUnitSelected,
            onQuickConnectMock = onQuickConnectMock,
            onDisconnect = onDisconnect,
            onOpenAdapterPicker = onOpenAdapterPicker,
        )

        if (isLandscape) {
            LandscapeWheelLayout(
                state = state,
                modifier = Modifier.weight(1f),
            )
        } else {
            PortraitWheelLayout(
                state = state,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DashboardHeader(
    state: TpmsUiState,
    onUnitSelected: (PressureUnit) -> Unit,
    onQuickConnectMock: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenAdapterPicker: () -> Unit,
) {
    val badgeColor = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> StatusNormalColor
        ConnectionStatus.CONNECTING -> StatusWarningColor
        ConnectionStatus.ERROR -> StatusLowColor
        ConnectionStatus.DISCONNECTED -> StatusNoDataColor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = badgeColor,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.size(10.dp),
                    ) {}
                    Column {
                        Text(
                            text = state.activeAdapterName ?: "Not Connected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (state.connectionStatus == ConnectionStatus.CONNECTED ||
                    state.connectionStatus == ConnectionStatus.CONNECTING
                ) {
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Disconnect")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onQuickConnectMock) {
                            Text("Mock")
                        }
                        Button(onClick = onOpenAdapterPicker) {
                            Text("Connect")
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Units:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PressureUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = state.settings.unit == unit,
                        onClick = { onUnitSelected(unit) },
                        label = { Text(unit.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PortraitWheelLayout(
    state: TpmsUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WheelPressureCard(
                wheel = Wheel.FRONT_LEFT,
                reading = state.snapshot[Wheel.FRONT_LEFT],
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WheelPressureCard(
                wheel = Wheel.FRONT_RIGHT,
                reading = state.snapshot[Wheel.FRONT_RIGHT],
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.1f),
            contentAlignment = Alignment.Center,
        ) {
            Focus3TopDownSilhouette(
                state = state,
                modifier = Modifier
                    .width(150.dp)
                    .fillMaxHeight(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WheelPressureCard(
                wheel = Wheel.REAR_LEFT,
                reading = state.snapshot[Wheel.REAR_LEFT],
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            WheelPressureCard(
                wheel = Wheel.REAR_RIGHT,
                reading = state.snapshot[Wheel.REAR_RIGHT],
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun LandscapeWheelLayout(
    state: TpmsUiState,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WheelPressureCard(
                wheel = Wheel.FRONT_LEFT,
                reading = state.snapshot[Wheel.FRONT_LEFT],
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            WheelPressureCard(
                wheel = Wheel.REAR_LEFT,
                reading = state.snapshot[Wheel.REAR_LEFT],
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }

        Box(
            modifier = Modifier
                .width(150.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Focus3TopDownSilhouette(
                state = state,
                modifier = Modifier
                    .width(140.dp)
                    .fillMaxHeight(0.9f),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WheelPressureCard(
                wheel = Wheel.FRONT_RIGHT,
                reading = state.snapshot[Wheel.FRONT_RIGHT],
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
            WheelPressureCard(
                wheel = Wheel.REAR_RIGHT,
                reading = state.snapshot[Wheel.REAR_RIGHT],
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

@Composable
private fun WheelPressureCard(
    wheel: Wheel,
    reading: WheelReading?,
    state: TpmsUiState,
    modifier: Modifier = Modifier,
) {
    val status = reading?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val accent = status.displayColor()
    val unit = state.settings.unit
    val valueText = formatPressure(reading?.pressureIn(unit), unit)

    Card(
        modifier = modifier,
        border = BorderStroke(2.dp, accent.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = wheel.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = status.displayLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (reading?.isAvailable == true) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = unit.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                if (reading?.error != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = reading.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun Focus3TopDownSilhouette(
    state: TpmsUiState,
    modifier: Modifier = Modifier,
) {
    val bodyStroke = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val glassFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

    val lfColor = (state.snapshot[Wheel.FRONT_LEFT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA).displayColor()
    val rfColor = (state.snapshot[Wheel.FRONT_RIGHT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA).displayColor()
    val lrColor = (state.snapshot[Wheel.REAR_LEFT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA).displayColor()
    val rrColor = (state.snapshot[Wheel.REAR_RIGHT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA).displayColor()

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bodyLeft = w * 0.18f
        val bodyWidth = w * 0.64f
        val bodyTop = h * 0.06f
        val bodyHeight = h * 0.88f

        // Car body outline
        drawRoundRect(
            color = bodyStroke,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(bodyWidth * 0.35f, bodyWidth * 0.35f),
            style = Stroke(width = 4f),
        )

        // Windshield
        drawRoundRect(
            color = glassFill,
            topLeft = Offset(bodyLeft + bodyWidth * 0.14f, bodyTop + bodyHeight * 0.20f),
            size = Size(bodyWidth * 0.72f, bodyHeight * 0.16f),
            cornerRadius = CornerRadius(14f, 14f),
        )

        // Rear window
        drawRoundRect(
            color = glassFill,
            topLeft = Offset(bodyLeft + bodyWidth * 0.16f, bodyTop + bodyHeight * 0.68f),
            size = Size(bodyWidth * 0.68f, bodyHeight * 0.13f),
            cornerRadius = CornerRadius(12f, 12f),
        )

        // 4 wheel indicators
        val wheelW = w * 0.12f
        val wheelH = h * 0.18f
        val wheelRadius = CornerRadius(8f, 8f)

        // Front Left
        drawRoundRect(
            color = lfColor,
            topLeft = Offset(bodyLeft - wheelW * 0.85f, bodyTop + bodyHeight * 0.14f),
            size = Size(wheelW, wheelH),
            cornerRadius = wheelRadius,
        )
        // Front Right
        drawRoundRect(
            color = rfColor,
            topLeft = Offset(bodyLeft + bodyWidth - wheelW * 0.15f, bodyTop + bodyHeight * 0.14f),
            size = Size(wheelW, wheelH),
            cornerRadius = wheelRadius,
        )
        // Rear Left
        drawRoundRect(
            color = lrColor,
            topLeft = Offset(bodyLeft - wheelW * 0.85f, bodyTop + bodyHeight * 0.66f),
            size = Size(wheelW, wheelH),
            cornerRadius = wheelRadius,
        )
        // Rear Right
        drawRoundRect(
            color = rrColor,
            topLeft = Offset(bodyLeft + bodyWidth - wheelW * 0.15f, bodyTop + bodyHeight * 0.66f),
            size = Size(wheelW, wheelH),
            cornerRadius = wheelRadius,
        )
    }
}

private fun formatPressure(value: Double?, unit: PressureUnit): String {
    if (value == null) return "--"
    return when (unit) {
        PressureUnit.BAR -> String.format(Locale.US, "%.2f", value)
        PressureUnit.PSI -> String.format(Locale.US, "%.1f", value)
        PressureUnit.KPA -> String.format(Locale.US, "%.0f", value)
    }
}
