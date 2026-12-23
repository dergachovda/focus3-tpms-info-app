package io.github.dergachovda.focus3tpms.logging

data class AppTelemetryInfo(
    val appVersionName: String = "unknown",
    val appVersionCode: Int = 0,
    val buildType: String = "unknown",
    val androidRelease: String = "unknown",
    val sdkInt: Int = 0,
    val deviceModel: String = "unknown",
) {
    fun formatSummary(): String =
        "app=$appVersionName ($appVersionCode/$buildType) android=$androidRelease (API $sdkInt) device=$deviceModel"

    companion object {
        /**
         * Combines manufacturer and model without duplicating a leading manufacturer prefix
         * (e.g., `"motorola"` + `"motorola edge 50 neo"` -> `"motorola edge 50 neo"`).
         */
        fun formatDeviceModel(manufacturer: String?, model: String?): String {
            val cleanManufacturer = manufacturer.orEmpty().trim()
            val cleanModel = model.orEmpty().trim()
            if (cleanManufacturer.isEmpty() && cleanModel.isEmpty()) return "unknown"
            if (cleanManufacturer.isEmpty()) return cleanModel
            if (cleanModel.isEmpty()) return cleanManufacturer

            val hasManufacturerPrefix =
                cleanModel.equals(cleanManufacturer, ignoreCase = true) ||
                    cleanModel.startsWith("$cleanManufacturer ", ignoreCase = true) ||
                    cleanModel.startsWith("$cleanManufacturer-", ignoreCase = true)
            return if (hasManufacturerPrefix) cleanModel else "$cleanManufacturer $cleanModel"
        }
    }
}
