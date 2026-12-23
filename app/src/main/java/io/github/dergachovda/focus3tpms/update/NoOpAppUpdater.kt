package io.github.dergachovda.focus3tpms.update

import java.io.File

object NoOpAppUpdater : AppUpdater {
    override val isSupported: Boolean = false

    override suspend fun checkForUpdates(
        currentVersionName: String,
        includePreReleases: Boolean,
    ): UpdateState = UpdateState.Idle

    override suspend fun downloadAndVerify(
        release: UpdateRelease,
        onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): UpdateState = UpdateState.Idle

    override fun canRequestPackageInstalls(): Boolean = false

    override fun launchInstaller(apkFile: File): Boolean = false

    override fun openInstallPermissionSettings(): Boolean = false

    override fun openReleaseInBrowser(url: String): Boolean = false

    override fun cleanupCachedApks() = Unit
}
