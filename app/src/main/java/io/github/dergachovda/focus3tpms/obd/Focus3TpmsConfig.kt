package io.github.dergachovda.focus3tpms.obd

import io.github.dergachovda.focus3tpms.config.AppConfig

/**
 * Verified Ford Focus 3 TPMS configuration (source: docs/torque-pro-focus3-tpms.csv).
 */
object Focus3TpmsConfig {
    val OBD_HEADER: String get() = AppConfig.obd.header

    enum class Wheel(
        val shortName: String,
        val displayName: String,
        val pid: String,
    ) {
        FRONT_LEFT("LF", "Front Left", "222813"),
        FRONT_RIGHT("RF", "Front Right", "222814"),
        REAR_RIGHT("RR", "Rear Right", "222815"),
        REAR_LEFT("LR", "Rear Left", "222816"),
    }

    val wheelPids: List<Wheel> = Wheel.entries

    /**
     * Raw sensor value representing `kPa * 3`: `((A * 256) + B + 22)`.
     */
    fun rawPressure(byteA: Int, byteB: Int): Int {
        require(byteA in 0..0xFF) { "byteA must be in 0..255, was $byteA" }
        require(byteB in 0..0xFF) { "byteB must be in 0..255, was $byteB" }
        return (byteA * 256) + byteB + 22
    }

    fun toKpa(byteA: Int, byteB: Int): Double = rawPressure(byteA, byteB) / 3.0

    fun toBar(byteA: Int, byteB: Int): Double = rawPressure(byteA, byteB) / 300.0

    fun toPsi(byteA: Int, byteB: Int): Double = rawPressure(byteA, byteB) * 0.145 / 3.0
}
