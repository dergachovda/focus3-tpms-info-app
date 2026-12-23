package io.github.dergachovda.focus3tpms.update

import java.io.File
import java.util.Locale

data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val isPreRelease: Boolean,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val sha256SumsUrl: String?,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: UpdateRelease) : UpdateState
    data class Downloading(
        val release: UpdateRelease,
        val bytesDownloaded: Long,
        val totalBytes: Long?,
    ) : UpdateState

    data class Verifying(val release: UpdateRelease) : UpdateState
    data class NeedsInstallPermission(
        val release: UpdateRelease,
        val apkFile: File,
    ) : UpdateState

    data class ReadyToInstall(
        val release: UpdateRelease,
        val apkFile: File,
    ) : UpdateState

    data class Error(
        val message: String,
        val releaseUrl: String? = null,
    ) : UpdateState
}

interface AppUpdater {
    val isSupported: Boolean

    suspend fun checkForUpdates(
        currentVersionName: String,
        includePreReleases: Boolean,
    ): UpdateState

    suspend fun downloadAndVerify(
        release: UpdateRelease,
        onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): UpdateState

    fun canRequestPackageInstalls(): Boolean
    fun launchInstaller(apkFile: File): Boolean
    fun openInstallPermissionSettings(): Boolean
    fun openReleaseInBrowser(url: String): Boolean
    fun cleanupCachedApks()

    companion object {
        fun isPreReleaseVersionName(versionName: String): Boolean {
            val lower = versionName.trim().lowercase(Locale.US)
            return lower.contains("dev") || lower.contains("rc") || lower.contains("beta") || lower.contains("alpha")
        }
    }
}
