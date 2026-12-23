package io.github.dergachovda.focus3tpms.domain

import io.github.dergachovda.focus3tpms.config.AppConfig
import io.github.dergachovda.focus3tpms.obd.Focus3TpmsConfig

enum class PressureUnit(val label: String) {
    BAR("BAR"),
    PSI("PSI"),
    KPA("kPa");

    fun fromBar(bar: Double): Double = when (this) {
        BAR -> bar
        PSI -> bar * PSI_PER_BAR
        KPA -> bar * KPA_PER_BAR
    }

    fun toBar(value: Double): Double = when (this) {
        BAR -> value
        PSI -> value / PSI_PER_BAR
        KPA -> value / KPA_PER_BAR
    }

    companion object {
        const val PSI_PER_BAR = 14.5
        const val KPA_PER_BAR = 100.0
    }
}

enum class PressureStatus {
    NORMAL,
    WARNING,
    LOW,
    HIGH,
    NO_DATA,
}

data class PressureThresholds(
    val lowBar: Double = AppConfig.thresholds.lowBar,
    val warningLowBar: Double = AppConfig.thresholds.warningLowBar,
    val highBar: Double = AppConfig.thresholds.highBar,
) {
    init {
        require(lowBar > 0.0) { "lowBar must be positive" }
        require(warningLowBar >= lowBar) { "warningLowBar must be >= lowBar" }
        require(highBar > warningLowBar) { "highBar must be > warningLowBar" }
    }

    fun evaluate(pressureBar: Double?): PressureStatus {
        if (pressureBar == null) return PressureStatus.NO_DATA
        return when {
            pressureBar < lowBar -> PressureStatus.LOW
            pressureBar < warningLowBar -> PressureStatus.WARNING
            pressureBar > highBar -> PressureStatus.HIGH
            else -> PressureStatus.NORMAL
        }
    }
}

data class WheelReading(
    val wheel: Focus3TpmsConfig.Wheel,
    val byteA: Int?,
    val byteB: Int?,
    val timestampMillis: Long,
    val error: String? = null,
) {
    val isAvailable: Boolean
        get() = byteA != null && byteB != null && error == null

    val pressureBar: Double?
        get() = if (isAvailable) Focus3TpmsConfig.toBar(byteA!!, byteB!!) else null

    val pressurePsi: Double?
        get() = if (isAvailable) Focus3TpmsConfig.toPsi(byteA!!, byteB!!) else null

    val pressureKpa: Double?
        get() = if (isAvailable) Focus3TpmsConfig.toKpa(byteA!!, byteB!!) else null

    fun pressureIn(unit: PressureUnit): Double? = when (unit) {
        PressureUnit.BAR -> pressureBar
        PressureUnit.PSI -> pressurePsi
        PressureUnit.KPA -> pressureKpa
    }

    fun status(thresholds: PressureThresholds = PressureThresholds()): PressureStatus =
        thresholds.evaluate(pressureBar)
}

data class TpmsSnapshot(
    val readings: Map<Focus3TpmsConfig.Wheel, WheelReading>,
    val updatedAtMillis: Long,
) {
    operator fun get(wheel: Focus3TpmsConfig.Wheel): WheelReading? = readings[wheel]

    fun isStale(
        nowMillis: Long,
        staleAfterMillis: Long = AppConfig.dashboard.minStaleAfterMillis,
    ): Boolean =
        (nowMillis - updatedAtMillis) > staleAfterMillis

    companion object {
        fun empty(nowMillis: Long = 0L): TpmsSnapshot = TpmsSnapshot(
            readings = Focus3TpmsConfig.wheelPids.associateWith { wheel ->
                WheelReading(
                    wheel = wheel,
                    byteA = null,
                    byteB = null,
                    timestampMillis = nowMillis,
                    error = "Not polled yet",
                )
            },
            updatedAtMillis = nowMillis,
        )
    }
}

data class ObdLogEntry(
    val timestampMillis: Long,
    val direction: Direction,
    val payload: String,
    val id: Long = 0L,
) {
    enum class Direction {
        TX,
        RX,
        INFO,
        ERROR,
    }
}
