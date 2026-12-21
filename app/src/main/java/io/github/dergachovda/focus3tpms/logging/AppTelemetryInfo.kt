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
}
