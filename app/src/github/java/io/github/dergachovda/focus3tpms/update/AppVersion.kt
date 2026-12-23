package io.github.dergachovda.focus3tpms.update

import java.util.Locale

data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val stage: Stage,
    val preReleaseNumber: Int = 0,
) : Comparable<AppVersion> {

    enum class Stage(val rank: Int) {
        ALPHA(0),
        DEV(1),
        BETA(2),
        RC(3),
        STABLE(4),
    }

    val isPreRelease: Boolean
        get() = stage != Stage.STABLE

    override fun compareTo(other: AppVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (stage.rank != other.stage.rank) return stage.rank.compareTo(other.stage.rank)
        return preReleaseNumber.compareTo(other.preReleaseNumber)
    }

    companion object {
        private val VERSION_REGEX = Regex(
            """^v?(\d+)\.(\d+)\.(\d+)(?:[-.]?(alpha|dev|beta|rc)[-.]?(\d+))?$""",
            RegexOption.IGNORE_CASE,
        )

        fun parse(raw: String): AppVersion? {
            val match = VERSION_REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val stageRaw = match.groupValues[4].lowercase(Locale.US)
            val preNumRaw = match.groupValues[5]

            val stage = when (stageRaw) {
                "" -> Stage.STABLE
                "alpha" -> Stage.ALPHA
                "dev" -> Stage.DEV
                "beta" -> Stage.BETA
                "rc" -> Stage.RC
                else -> return null
            }
            val preReleaseNumber = if (stage == Stage.STABLE) {
                0
            } else {
                preNumRaw.toIntOrNull() ?: return null
            }
            return AppVersion(
                major = major,
                minor = minor,
                patch = patch,
                stage = stage,
                preReleaseNumber = preReleaseNumber,
            )
        }
    }
}
