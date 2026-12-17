package io.github.dergachovda.focus3tpms.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dergachovda.focus3tpms.domain.PressureStatus
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.ui.ConnectionStatus
import io.github.dergachovda.focus3tpms.ui.TpmsUiState
import java.util.Locale

private val IpcBlack = Color(0xFF000000)
private val IpcDeepBlue = Color(0xFF041438)
private val IpcGlowBlue = Color(0xFF1446B8)
private val IpcBrightCyan = Color(0xFF38BDF8)

private val StatusNormalColor = Color(0xFFF8FAFC)
private val StatusWarningColor = Color(0xFFFBBF24)
private val StatusLowColor = Color(0xFFEF4444)
private val StatusHighColor = Color(0xFFFB923C)
private val StatusNoDataColor = Color(0xFF64748B)

fun PressureStatus.displayColor(): Color = when (this) {
    PressureStatus.NORMAL -> StatusNormalColor
    PressureStatus.WARNING -> StatusWarningColor
    PressureStatus.LOW -> StatusLowColor
    PressureStatus.HIGH -> StatusHighColor
    PressureStatus.NO_DATA -> StatusNoDataColor
}

@Composable
fun CarTpmsDashboard(
    state: TpmsUiState,
    onOpenMenu: () -> Unit,
    onOpenAdapterPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to IpcBlack,
            0.42f to IpcBlack,
            0.78f to IpcDeepBlue,
            1.00f to IpcGlowBlue.copy(alpha = 0.78f),
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .safeDrawingPadding(),
    ) {
        // Minimal top bar: tiny connection dot on left, menu button on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConnectionDotPill(
                state = state,
                onClick = onOpenAdapterPicker,
            )

            IconButton(onClick = onOpenMenu) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "Menu",
                    tint = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        // Centered Focus 3 IPC car with 4 compact wheel values right beside the wheels
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .height(340.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                // Left side wheels (LF top, LR bottom)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 58.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    CompactWheelValue(
                        reading = state.snapshot[Wheel.FRONT_LEFT],
                        state = state,
                        alignEnd = true,
                    )
                    CompactWheelValue(
                        reading = state.snapshot[Wheel.REAR_LEFT],
                        state = state,
                        alignEnd = true,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Iconic top-down white Focus 3 silhouette with headlight beams & red taillights
                Focus3IpcCarGraphic(
                    state = state,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(0.46f),
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Right side wheels (RF top, RR bottom)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 58.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    CompactWheelValue(
                        reading = state.snapshot[Wheel.FRONT_RIGHT],
                        state = state,
                        alignEnd = false,
                    )
                    CompactWheelValue(
                        reading = state.snapshot[Wheel.REAR_RIGHT],
                        state = state,
                        alignEnd = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionDotPill(
    state: TpmsUiState,
    onClick: () -> Unit,
) {
    val dotColor = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> Color(0xFF22C55E)
        ConnectionStatus.CONNECTING -> StatusWarningColor
        ConnectionStatus.ERROR -> StatusLowColor
        ConnectionStatus.DISCONNECTED -> StatusNoDataColor
    }
    val label = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> if (state.isMockMode) "MOCK" else "OBD"
        ConnectionStatus.CONNECTING -> "..."
        ConnectionStatus.ERROR -> "ERR"
        ConnectionStatus.DISCONNECTED -> "OFF"
    }

    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
private fun CompactWheelValue(
    reading: WheelReading?,
    state: TpmsUiState,
    alignEnd: Boolean,
) {
    val status = reading?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val valueColor = status.displayColor()
    val unit = state.settings.unit
    val valueText = formatPressure(reading?.pressureIn(unit), unit)

    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = valueText,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            letterSpacing = (-0.5).sp,
        )
        Text(
            text = unit.label.lowercase(Locale.US),
            fontSize = 11.sp,
            color = if (status == PressureStatus.NORMAL || status == PressureStatus.NO_DATA) {
                IpcBrightCyan.copy(alpha = 0.65f)
            } else {
                valueColor.copy(alpha = 0.85f)
            },
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
    }
}

@Composable
private fun Focus3IpcCarGraphic(
    state: TpmsUiState,
    modifier: Modifier = Modifier,
) {
    val lfStatus = state.snapshot[Wheel.FRONT_LEFT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val rfStatus = state.snapshot[Wheel.FRONT_RIGHT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val lrStatus = state.snapshot[Wheel.REAR_LEFT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val rrStatus = state.snapshot[Wheel.REAR_RIGHT]?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val bodyLeft = w * 0.16f
        val bodyRight = w * 0.84f
        val bodyWidth = bodyRight - bodyLeft
        val bodyTop = h * 0.14f
        val bodyBottom = h * 0.90f
        val bodyHeight = bodyBottom - bodyTop

        // Subtle blue IPC aura behind car
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    IpcBrightCyan.copy(alpha = 0.22f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.55f),
                radius = w * 0.85f,
            ),
            topLeft = Offset(-w * 0.2f, h * 0.12f),
            size = Size(w * 1.4f, h * 0.86f),
        )

        // Headlight beams (top-left & top-right)
        drawHeadlightBeam(
            originX = bodyLeft + bodyWidth * 0.18f,
            originY = bodyTop + bodyHeight * 0.03f,
            spreadX = bodyWidth * 0.26f,
            beamHeight = h * 0.13f,
        )
        drawHeadlightBeam(
            originX = bodyRight - bodyWidth * 0.18f,
            originY = bodyTop + bodyHeight * 0.03f,
            spreadX = bodyWidth * 0.26f,
            beamHeight = h * 0.13f,
        )

        // Wheel subtle glow ticks (only highlight strongly when warning/low/high)
        drawWheelMarker(
            x = bodyLeft - w * 0.06f,
            y = bodyTop + bodyHeight * 0.17f,
            markerW = w * 0.07f,
            markerH = bodyHeight * 0.16f,
            status = lfStatus,
        )
        drawWheelMarker(
            x = bodyRight - w * 0.01f,
            y = bodyTop + bodyHeight * 0.17f,
            markerW = w * 0.07f,
            markerH = bodyHeight * 0.16f,
            status = rfStatus,
        )
        drawWheelMarker(
            x = bodyLeft - w * 0.06f,
            y = bodyTop + bodyHeight * 0.67f,
            markerW = w * 0.07f,
            markerH = bodyHeight * 0.16f,
            status = lrStatus,
        )
        drawWheelMarker(
            x = bodyRight - w * 0.01f,
            y = bodyTop + bodyHeight * 0.67f,
            markerW = w * 0.07f,
            markerH = bodyHeight * 0.16f,
            status = rrStatus,
        )

        // Side mirrors
        val mirrorY = bodyTop + bodyHeight * 0.30f
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(bodyLeft - w * 0.08f, mirrorY),
            size = Size(w * 0.10f, bodyHeight * 0.055f),
            cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(bodyRight - w * 0.02f, mirrorY),
            size = Size(w * 0.10f, bodyHeight * 0.055f),
            cornerRadius = CornerRadius(6f, 6f),
        )

        // Main white Focus 3 body silhouette
        val bodyBrush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFFCBD5E1),
                0.22f to Color(0xFFFFFFFF),
                0.50f to Color(0xFFF8FAFC),
                0.78f to Color(0xFFFFFFFF),
                1.0f to Color(0xFFCBD5E1),
            ),
            startX = bodyLeft,
            endX = bodyRight,
        )
        drawRoundRect(
            brush = bodyBrush,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(bodyWidth * 0.42f, bodyWidth * 0.36f),
        )

        // Subtle hood lines
        drawLine(
            color = Color(0xFF94A3B8).copy(alpha = 0.45f),
            start = Offset(bodyLeft + bodyWidth * 0.22f, bodyTop + bodyHeight * 0.07f),
            end = Offset(bodyLeft + bodyWidth * 0.27f, bodyTop + bodyHeight * 0.25f),
            strokeWidth = 2f,
        )
        drawLine(
            color = Color(0xFF94A3B8).copy(alpha = 0.45f),
            start = Offset(bodyRight - bodyWidth * 0.22f, bodyTop + bodyHeight * 0.07f),
            end = Offset(bodyRight - bodyWidth * 0.27f, bodyTop + bodyHeight * 0.25f),
            strokeWidth = 2f,
        )

        // Windshield (curved dark glass)
        val windshield = Path().apply {
            moveTo(bodyLeft + bodyWidth * 0.14f, bodyTop + bodyHeight * 0.27f)
            quadraticTo(
                w * 0.5f,
                bodyTop + bodyHeight * 0.21f,
                bodyRight - bodyWidth * 0.14f,
                bodyTop + bodyHeight * 0.27f,
            )
            lineTo(bodyRight - bodyWidth * 0.20f, bodyTop + bodyHeight * 0.41f)
            quadraticTo(
                w * 0.5f,
                bodyTop + bodyHeight * 0.38f,
                bodyLeft + bodyWidth * 0.20f,
                bodyTop + bodyHeight * 0.41f,
            )
            close()
        }
        drawPath(path = windshield, color = Color(0xFF0B1120))

        // Roof panel highlight
        drawRoundRect(
            color = Color(0xFFFFFFFF),
            topLeft = Offset(bodyLeft + bodyWidth * 0.21f, bodyTop + bodyHeight * 0.42f),
            size = Size(bodyWidth * 0.58f, bodyHeight * 0.30f),
            cornerRadius = CornerRadius(12f, 12f),
        )
        drawRoundRect(
            color = Color(0xFFCBD5E1).copy(alpha = 0.6f),
            topLeft = Offset(bodyLeft + bodyWidth * 0.21f, bodyTop + bodyHeight * 0.42f),
            size = Size(bodyWidth * 0.58f, bodyHeight * 0.30f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = 1.5f),
        )

        // Left & right side windows
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(bodyLeft + bodyWidth * 0.08f, bodyTop + bodyHeight * 0.36f),
            size = Size(bodyWidth * 0.09f, bodyHeight * 0.38f),
            cornerRadius = CornerRadius(8f, 8f),
        )
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(bodyRight - bodyWidth * 0.17f, bodyTop + bodyHeight * 0.36f),
            size = Size(bodyWidth * 0.09f, bodyHeight * 0.38f),
            cornerRadius = CornerRadius(8f, 8f),
        )

        // Rear window
        val rearWindow = Path().apply {
            moveTo(bodyLeft + bodyWidth * 0.20f, bodyTop + bodyHeight * 0.74f)
            quadraticTo(
                w * 0.5f,
                bodyTop + bodyHeight * 0.76f,
                bodyRight - bodyWidth * 0.20f,
                bodyTop + bodyHeight * 0.74f,
            )
            lineTo(bodyRight - bodyWidth * 0.16f, bodyTop + bodyHeight * 0.85f)
            quadraticTo(
                w * 0.5f,
                bodyTop + bodyHeight * 0.88f,
                bodyLeft + bodyWidth * 0.16f,
                bodyTop + bodyHeight * 0.85f,
            )
            close()
        }
        drawPath(path = rearWindow, color = Color(0xFF0B1120))

        // Red taillight glows (Focus 3 IPC rear corners)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFEF4444), Color(0xFFEF4444).copy(alpha = 0.0f)),
                center = Offset(bodyLeft + bodyWidth * 0.18f, bodyBottom - bodyHeight * 0.02f),
                radius = bodyWidth * 0.24f,
            ),
            topLeft = Offset(bodyLeft - bodyWidth * 0.06f, bodyBottom - bodyHeight * 0.08f),
            size = Size(bodyWidth * 0.48f, bodyHeight * 0.12f),
        )
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFEF4444), Color(0xFFEF4444).copy(alpha = 0.0f)),
                center = Offset(bodyRight - bodyWidth * 0.18f, bodyBottom - bodyHeight * 0.02f),
                radius = bodyWidth * 0.24f,
            ),
            topLeft = Offset(bodyRight - bodyWidth * 0.42f, bodyBottom - bodyHeight * 0.08f),
            size = Size(bodyWidth * 0.48f, bodyHeight * 0.12f),
        )
    }
}

private fun DrawScope.drawHeadlightBeam(
    originX: Float,
    originY: Float,
    spreadX: Float,
    beamHeight: Float,
) {
    val beam = Path().apply {
        moveTo(originX - spreadX * 0.35f, originY)
        lineTo(originX + spreadX * 0.35f, originY)
        lineTo(originX + spreadX * 0.75f, originY - beamHeight)
        lineTo(originX - spreadX * 0.75f, originY - beamHeight)
        close()
    }
    drawPath(
        path = beam,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.0f),
                Color(0xFFE0F2FE).copy(alpha = 0.45f),
                Color.White.copy(alpha = 0.85f),
            ),
            startY = originY - beamHeight,
            endY = originY,
        ),
    )
}

private fun DrawScope.drawWheelMarker(
    x: Float,
    y: Float,
    markerW: Float,
    markerH: Float,
    status: PressureStatus,
) {
    val color = when (status) {
        PressureStatus.NORMAL -> Color(0xFF1E293B)
        PressureStatus.NO_DATA -> Color(0xFF1E293B).copy(alpha = 0.7f)
        PressureStatus.WARNING -> StatusWarningColor
        PressureStatus.LOW -> StatusLowColor
        PressureStatus.HIGH -> StatusHighColor
    }
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(markerW, markerH),
        cornerRadius = CornerRadius(6f, 6f),
    )
}

private fun formatPressure(value: Double?, unit: PressureUnit): String {
    if (value == null) return "--"
    return when (unit) {
        PressureUnit.BAR -> String.format(Locale.US, "%.2f", value)
        PressureUnit.PSI -> String.format(Locale.US, "%.1f", value)
        PressureUnit.KPA -> String.format(Locale.US, "%.0f", value)
    }
}
