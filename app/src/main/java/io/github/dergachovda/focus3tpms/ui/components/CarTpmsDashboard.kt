package io.github.dergachovda.focus3tpms.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.domain.PressureStatus
import io.github.dergachovda.focus3tpms.domain.PressureUnit
import io.github.dergachovda.focus3tpms.domain.WheelReading
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig.Wheel
import io.github.dergachovda.focus3tpms.ui.CarSilhouetteColor
import io.github.dergachovda.focus3tpms.ui.ConnectionStatus
import io.github.dergachovda.focus3tpms.ui.DashboardBackgroundStyle
import io.github.dergachovda.focus3tpms.ui.PressureTextSize
import io.github.dergachovda.focus3tpms.ui.TpmsUiState
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val IpcBlack = Color(0xFF000000)
private val IpcDeepBlue = Color(0xFF041438)
private val IpcGlowBlue = Color(0xFF1446B8)
private val IpcBrightCyan = Color(0xFF38BDF8)

private val StatusNormalColor = Color(0xFFF8FAFC)
private val StatusWarningColor = Color(0xFFFBBF24)
private val StatusLowColor = Color(0xFFEF4444)
private val StatusHighColor = Color(0xFFFB923C)
private val StatusNoDataColor = Color(0xFF94A3B8)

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
    onRetryConnection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val keepScreenOn = state.settings.keepScreenOnWhenConnected &&
        state.connectionStatus == ConnectionStatus.CONNECTED
    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    var nowMillis by remember(state.snapshot.updatedAtMillis) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(state.snapshot.updatedAtMillis) {
        if (state.snapshot.updatedAtMillis > 0L) {
            nowMillis = System.currentTimeMillis()
            while (true) {
                delay(1_000L)
                nowMillis = System.currentTimeMillis()
            }
        }
    }

    val hasReadings = state.snapshot.updatedAtMillis > 0L
    val staleAfterMillis = maxOf(
        AppConfig.dashboard.minStaleAfterMillis,
        state.settings.pollingIntervalMillis * AppConfig.dashboard.stalePollingMultiplier,
    )
    val isStale = hasReadings && state.snapshot.isStale(nowMillis, staleAfterMillis)
    val ageSeconds = if (hasReadings) {
        ((nowMillis - state.snapshot.updatedAtMillis) / 1_000L).coerceAtLeast(0L)
    } else {
        0L
    }
    val isDimmed = hasReadings && (isStale || state.connectionStatus != ConnectionStatus.CONNECTED)

    val backgroundBrush = state.settings.dashboardBackground.backgroundBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .safeDrawingPadding(),
    ) {
        // Minimal top bar: connection pill on left, menu button on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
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

        // Centered Focus 3 IPC car with 4 wheel values aligned to front/rear axles
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val textScale = state.settings.pressureTextSize.scale
            val horizontalGap = 8.dp
            val minSideColumnWidth = (104f * textScale.coerceAtLeast(1f)).dp
            val maxCarWidthForWidth = (maxWidth - horizontalGap * 2 - minSideColumnWidth * 2).coerceAtLeast(64.dp)
            val carHeight = minOf(maxHeight, maxCarWidthForWidth / 0.46f).coerceAtLeast(120.dp)
            val carWidth = carHeight * 0.46f
            val rowMaxWidth = (carWidth + horizontalGap * 2 + (280f * textScale.coerceAtLeast(1f)).dp)
                .coerceAtMost(maxWidth)

            val heightFraction = ((carHeight.value - 220f) / (380f - 220f)).coerceIn(0f, 1f)
            val basePressureSp = 28f + heightFraction * (42f - 28f)
            val pressureFontSize = (basePressureSp * textScale).coerceIn(22f, 58f).sp

            Row(
                modifier = Modifier
                    .width(rowMaxWidth)
                    .height(carHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                // Left side wheels (LF aligned to front axle, LR aligned to rear axle)
                AxleAlignedWheelColumn(
                    alignEnd = true,
                    frontContent = {
                        CompactWheelValue(
                            wheelLabel = "LF",
                            reading = state.snapshot[Wheel.FRONT_LEFT],
                            state = state,
                            alignEnd = true,
                            pressureFontSize = pressureFontSize,
                            textScale = textScale,
                            isDimmed = isDimmed,
                        )
                    },
                    rearContent = {
                        CompactWheelValue(
                            wheelLabel = "LR",
                            reading = state.snapshot[Wheel.REAR_LEFT],
                            state = state,
                            alignEnd = true,
                            pressureFontSize = pressureFontSize,
                            textScale = textScale,
                            isDimmed = isDimmed,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )

                Spacer(modifier = Modifier.width(horizontalGap))

                // Iconic top-down Focus 3 silhouette with headlight beams & red taillights
                Focus3IpcCarGraphic(
                    state = state,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(0.46f),
                )

                Spacer(modifier = Modifier.width(horizontalGap))

                // Right side wheels (RF aligned to front axle, RR aligned to rear axle)
                AxleAlignedWheelColumn(
                    alignEnd = false,
                    frontContent = {
                        CompactWheelValue(
                            wheelLabel = "RF",
                            reading = state.snapshot[Wheel.FRONT_RIGHT],
                            state = state,
                            alignEnd = false,
                            pressureFontSize = pressureFontSize,
                            textScale = textScale,
                            isDimmed = isDimmed,
                        )
                    },
                    rearContent = {
                        CompactWheelValue(
                            wheelLabel = "RR",
                            reading = state.snapshot[Wheel.REAR_RIGHT],
                            state = state,
                            alignEnd = false,
                            pressureFontSize = pressureFontSize,
                            textScale = textScale,
                            isDimmed = isDimmed,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        // Bottom status / action strip
        DashboardStatusStrip(
            state = state,
            hasReadings = hasReadings,
            isStale = isStale,
            ageSeconds = ageSeconds,
            onOpenAdapterPicker = onOpenAdapterPicker,
            onRetryConnection = onRetryConnection,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun DashboardStatusStrip(
    state: TpmsUiState,
    hasReadings: Boolean,
    isStale: Boolean,
    ageSeconds: Long,
    onOpenAdapterPicker: () -> Unit,
    onRetryConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        when (state.connectionStatus) {
            ConnectionStatus.DISCONNECTED -> {
                val actionLabel = if (state.canRetry && state.lastAdapterName != null) {
                    "Reconnect ${state.lastAdapterName}"
                } else {
                    "Tap to connect adapter"
                }
                val actionClick = if (state.canRetry) onRetryConnection else onOpenAdapterPicker
                Surface(
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clickable(onClick = actionClick),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }

            ConnectionStatus.CONNECTING -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 6.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = StatusWarningColor,
                    )
                    Text(
                        text = "Connecting to ${state.activeAdapterName ?: "adapter"}...",
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusWarningColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            ConnectionStatus.CONNECTED -> {
                val (text, color) = when {
                    !hasReadings -> "Connected • waiting for data..." to StatusNoDataColor
                    isStale -> "Stale • ${ageSeconds}s ago" to StatusWarningColor
                    else -> "Live • updated ${ageSeconds}s ago" to StatusNoDataColor
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }

            ConnectionStatus.ERROR -> {
                Surface(
                    color = StatusLowColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StatusLowColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Error,
                            contentDescription = "Connection error",
                            tint = StatusLowColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.canRetry) {
                            TextButton(
                                onClick = onRetryConnection,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Retry",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        TextButton(
                            onClick = onOpenAdapterPicker,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Adapters",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AxleAlignedWheelColumn(
    alignEnd: Boolean,
    frontContent: @Composable () -> Unit,
    rearContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            frontContent()
            rearContent()
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val frontPlaceable = measurables[0].measure(childConstraints)
        val rearPlaceable = measurables[1].measure(childConstraints)

        val totalWidth = constraints.maxWidth
        val totalHeight = constraints.maxHeight

        val frontCenterY = (totalHeight * 0.33f).roundToInt()
        val rearCenterY = (totalHeight * 0.71f).roundToInt()

        var frontY = (frontCenterY - frontPlaceable.height / 2)
            .coerceIn(0, (totalHeight - frontPlaceable.height).coerceAtLeast(0))
        var rearY = (rearCenterY - rearPlaceable.height / 2)
            .coerceIn(0, (totalHeight - rearPlaceable.height).coerceAtLeast(0))

        val minGapPx = 4.dp.roundToPx()
        if (frontY + frontPlaceable.height + minGapPx > rearY) {
            val overflow = frontY + frontPlaceable.height + minGapPx - rearY
            frontY = (frontY - overflow / 2).coerceAtLeast(0)
            rearY = (frontY + frontPlaceable.height + minGapPx)
                .coerceAtMost((totalHeight - rearPlaceable.height).coerceAtLeast(0))
        }

        val frontX = if (alignEnd) (totalWidth - frontPlaceable.width).coerceAtLeast(0) else 0
        val rearX = if (alignEnd) (totalWidth - rearPlaceable.width).coerceAtLeast(0) else 0

        layout(totalWidth, totalHeight) {
            frontPlaceable.placeRelative(x = frontX, y = frontY)
            rearPlaceable.placeRelative(x = rearX, y = rearY)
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

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(50),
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
                    color = Color.White.copy(alpha = 0.85f),
                    letterSpacing = 0.8.sp,
                )
            }
        }
    }
}

@Composable
private fun CompactWheelValue(
    wheelLabel: String,
    reading: WheelReading?,
    state: TpmsUiState,
    alignEnd: Boolean,
    pressureFontSize: TextUnit,
    textScale: Float = 1f,
    isDimmed: Boolean = false,
) {
    val labelScale = (0.9f + 0.1f * textScale).coerceIn(0.9f, 1.15f)
    val labelFontSize = (11f * labelScale).sp
    val iconSize = (14f * labelScale).dp
    val status = reading?.status(state.settings.thresholds) ?: PressureStatus.NO_DATA
    val valueColor = status.displayColor()
    val unit = state.settings.unit
    val valueText = formatPressure(reading?.pressureIn(unit), unit)
    val isSleepingOrNoData = state.connectionStatus == ConnectionStatus.CONNECTED && reading?.error != null
    val subLabel = if (isSleepingOrNoData) {
        if (reading.error?.contains("NO DATA", ignoreCase = true) == true) "Asleep" else "No data"
    } else {
        unit.label.lowercase(Locale.US)
    }
    val subLabelColor = when {
        isSleepingOrNoData -> StatusNoDataColor
        status == PressureStatus.NORMAL || status == PressureStatus.NO_DATA -> StatusNoDataColor
        else -> valueColor.copy(alpha = 0.9f)
    }
    val statusIcon = when (status) {
        PressureStatus.WARNING -> Icons.Filled.Warning to "Warning pressure"
        PressureStatus.LOW -> Icons.Filled.Error to "Low pressure"
        PressureStatus.HIGH -> Icons.Filled.ArrowUpward to "High pressure"
        PressureStatus.NORMAL, PressureStatus.NO_DATA -> null
    }

    Column(
        modifier = Modifier.alpha(if (isDimmed) 0.45f else 1f),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (alignEnd && statusIcon != null) {
                Icon(
                    imageVector = statusIcon.first,
                    contentDescription = statusIcon.second,
                    tint = valueColor,
                    modifier = Modifier.size(iconSize),
                )
            }
            Text(
                text = wheelLabel,
                fontSize = labelFontSize,
                fontWeight = FontWeight.Medium,
                color = StatusNoDataColor,
            )
            if (!alignEnd && statusIcon != null) {
                Icon(
                    imageVector = statusIcon.first,
                    contentDescription = statusIcon.second,
                    tint = valueColor,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        Text(
            text = valueText,
            fontSize = pressureFontSize,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            text = subLabel,
            fontSize = labelFontSize,
            color = subLabelColor,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
    }
}

@Composable
internal fun DashboardAppearancePreview(
    backgroundStyle: DashboardBackgroundStyle,
    carColor: CarSilhouetteColor,
    pressureTextSize: PressureTextSize,
    unit: PressureUnit,
    modifier: Modifier = Modifier,
) {
    val sampleBar = 2.25
    val sampleText = formatPressure(unit.fromBar(sampleBar), unit)
    val previewPressureSize = (24f * pressureTextSize.scale).coerceIn(18f, 36f).sp

    Box(
        modifier = modifier
            .background(backgroundStyle.backgroundBrush(), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Focus3IpcCarCanvas(
                lfStatus = PressureStatus.NORMAL,
                rfStatus = PressureStatus.NORMAL,
                lrStatus = PressureStatus.NORMAL,
                rrStatus = PressureStatus.NORMAL,
                auraColor = backgroundStyle.auraColor(),
                carColor = carColor,
                modifier = Modifier
                    .width(44.dp)
                    .height(96.dp),
            )
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "LF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = StatusNoDataColor,
                )
                Text(
                    text = sampleText,
                    fontSize = previewPressureSize,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusNormalColor,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = unit.label.lowercase(Locale.US),
                    fontSize = 11.sp,
                    color = StatusNoDataColor,
                )
            }
        }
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

    Focus3IpcCarCanvas(
        lfStatus = lfStatus,
        rfStatus = rfStatus,
        lrStatus = lrStatus,
        rrStatus = rrStatus,
        auraColor = state.settings.dashboardBackground.auraColor(),
        carColor = state.settings.carColor,
        modifier = modifier,
    )
}

@Composable
private fun Focus3IpcCarCanvas(
    lfStatus: PressureStatus,
    rfStatus: PressureStatus,
    lrStatus: PressureStatus,
    rrStatus: PressureStatus,
    auraColor: Color?,
    carColor: CarSilhouetteColor,
    modifier: Modifier = Modifier,
) {
    val bodyPalette = remember(carColor) { carColor.bodyPalette() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val bodyLeft = w * 0.16f
        val bodyRight = w * 0.84f
        val bodyWidth = bodyRight - bodyLeft
        val bodyTop = h * 0.14f
        val bodyBottom = h * 0.90f
        val bodyHeight = bodyBottom - bodyTop

        // Subtle IPC aura behind car (disabled in Pure Black mode)
        if (auraColor != null) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraColor,
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, h * 0.55f),
                    radius = w * 0.85f,
                ),
                topLeft = Offset(-w * 0.2f, h * 0.12f),
                size = Size(w * 1.4f, h * 0.86f),
            )
        }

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
            color = bodyPalette.mirrorColor,
            topLeft = Offset(bodyLeft - w * 0.08f, mirrorY),
            size = Size(w * 0.10f, bodyHeight * 0.055f),
            cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
            color = bodyPalette.mirrorColor,
            topLeft = Offset(bodyRight - w * 0.02f, mirrorY),
            size = Size(w * 0.10f, bodyHeight * 0.055f),
            cornerRadius = CornerRadius(6f, 6f),
        )

        // Main Focus 3 body silhouette
        val bodyBrush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to bodyPalette.edgeColor,
                0.22f to bodyPalette.highlightColor,
                0.50f to bodyPalette.centerColor,
                0.78f to bodyPalette.highlightColor,
                1.0f to bodyPalette.edgeColor,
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
        drawRoundRect(
            color = bodyPalette.bodyOutlineColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(bodyWidth * 0.42f, bodyWidth * 0.36f),
            style = Stroke(width = 1.5f),
        )

        // Subtle hood lines
        drawLine(
            color = bodyPalette.hoodLineColor,
            start = Offset(bodyLeft + bodyWidth * 0.22f, bodyTop + bodyHeight * 0.07f),
            end = Offset(bodyLeft + bodyWidth * 0.27f, bodyTop + bodyHeight * 0.25f),
            strokeWidth = 2f,
        )
        drawLine(
            color = bodyPalette.hoodLineColor,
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
            color = bodyPalette.roofColor,
            topLeft = Offset(bodyLeft + bodyWidth * 0.21f, bodyTop + bodyHeight * 0.42f),
            size = Size(bodyWidth * 0.58f, bodyHeight * 0.30f),
            cornerRadius = CornerRadius(12f, 12f),
        )
        drawRoundRect(
            color = bodyPalette.roofBorderColor,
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
        PressureStatus.NORMAL -> Color(0xFF475569)
        PressureStatus.NO_DATA -> Color(0xFF334155).copy(alpha = 0.75f)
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
    if (status == PressureStatus.NORMAL || status == PressureStatus.NO_DATA) {
        drawRoundRect(
            color = StatusNoDataColor.copy(alpha = if (status == PressureStatus.NORMAL) 0.65f else 0.45f),
            topLeft = Offset(x, y),
            size = Size(markerW, markerH),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.5f),
        )
    }
}

private data class CarBodyPalette(
    val edgeColor: Color,
    val highlightColor: Color,
    val centerColor: Color,
    val mirrorColor: Color,
    val hoodLineColor: Color,
    val roofColor: Color,
    val roofBorderColor: Color,
    val bodyOutlineColor: Color,
)

private fun DashboardBackgroundStyle.backgroundBrush(): Brush = when (this) {
    DashboardBackgroundStyle.IPC_BLUE -> Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to IpcBlack,
            0.42f to IpcBlack,
            0.78f to IpcDeepBlue,
            1.00f to IpcGlowBlue.copy(alpha = 0.78f),
        ),
    )
    DashboardBackgroundStyle.PURE_BLACK -> Brush.verticalGradient(
        colors = listOf(IpcBlack, IpcBlack),
    )
    DashboardBackgroundStyle.CARBON_GRAPHITE -> Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to IpcBlack,
            0.45f to Color(0xFF0A0F1A),
            0.80f to Color(0xFF111827),
            1.00f to Color(0xFF1E293B).copy(alpha = 0.85f),
        ),
    )
    DashboardBackgroundStyle.RED_GLOW -> Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to IpcBlack,
            0.42f to IpcBlack,
            0.78f to Color(0xFF2A060A),
            1.00f to Color(0xFF7F1D1D).copy(alpha = 0.80f),
        ),
    )
    DashboardBackgroundStyle.EMERALD_GLOW -> Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to IpcBlack,
            0.42f to IpcBlack,
            0.78f to Color(0xFF022C22),
            1.00f to Color(0xFF065F46).copy(alpha = 0.80f),
        ),
    )
}

private fun DashboardBackgroundStyle.auraColor(): Color? = when (this) {
    DashboardBackgroundStyle.IPC_BLUE -> IpcBrightCyan.copy(alpha = 0.22f)
    DashboardBackgroundStyle.PURE_BLACK -> null
    DashboardBackgroundStyle.CARBON_GRAPHITE -> Color(0xFF94A3B8).copy(alpha = 0.16f)
    DashboardBackgroundStyle.RED_GLOW -> Color(0xFFEF4444).copy(alpha = 0.22f)
    DashboardBackgroundStyle.EMERALD_GLOW -> Color(0xFF10B981).copy(alpha = 0.20f)
}

private fun CarSilhouetteColor.bodyPalette(): CarBodyPalette {
    if (this == CarSilhouetteColor.FROZEN_WHITE) {
        return CarBodyPalette(
            edgeColor = Color(0xFFCBD5E1),
            highlightColor = Color(0xFFFFFFFF),
            centerColor = Color(0xFFF8FAFC),
            mirrorColor = Color(0xFFE2E8F0),
            hoodLineColor = Color(0xFF94A3B8).copy(alpha = 0.45f),
            roofColor = Color(0xFFFFFFFF),
            roofBorderColor = Color(0xFFCBD5E1).copy(alpha = 0.6f),
            bodyOutlineColor = Color(0xFFE2E8F0).copy(alpha = 0.35f),
        )
    }
    val base = Color(swatchHex)
    val isDark = base.luminance() < 0.22f
    return CarBodyPalette(
        edgeColor = lerp(base, Color.Black, 0.30f),
        highlightColor = lerp(base, Color.White, 0.22f),
        centerColor = base,
        mirrorColor = lerp(base, Color.Black, 0.12f),
        hoodLineColor = if (isDark) {
            lerp(base, Color.White, 0.32f).copy(alpha = 0.45f)
        } else {
            lerp(base, Color.Black, 0.35f).copy(alpha = 0.45f)
        },
        roofColor = lerp(base, Color.White, 0.14f),
        roofBorderColor = if (isDark) {
            lerp(base, Color.White, 0.22f).copy(alpha = 0.50f)
        } else {
            lerp(base, Color.Black, 0.25f).copy(alpha = 0.60f)
        },
        bodyOutlineColor = if (isDark) {
            Color(0xFF64748B).copy(alpha = 0.75f)
        } else {
            lerp(base, Color.White, 0.25f).copy(alpha = 0.35f)
        },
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
