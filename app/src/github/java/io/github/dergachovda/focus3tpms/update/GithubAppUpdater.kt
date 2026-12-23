package io.github.dergachovda.focus3tpms.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.dergachovda.focus3tpms.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class GithubAppUpdater(
    private val context: Context,
) : AppUpdater {

    override val isSupported: Boolean = true

    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_DIR_NAME)

    override suspend fun checkForUpdates(
        currentVersionName: String,
        includePreReleases: Boolean,
    ): UpdateState = withContext(Dispatchers.IO) {
        try {
            val json = fetchText(
                url = RELEASES_API_URL,
                accept = "application/vnd.github+json",
            )
            val latest = GitHubReleaseParser.findLatestUpdate(
                releasesJson = json,
                currentVersionName = currentVersionName,
                includePreReleases = includePreReleases,
            )
            if (latest == null) {
                UpdateState.UpToDate(currentVersionName)
            } else {
                UpdateState.Available(latest)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateState.Error(
                message = "Update check failed: ${e.message ?: "network error"}",
                releaseUrl = RELEASES_PAGE_URL,
            )
        }
    }

    override suspend fun downloadAndVerify(
        release: UpdateRelease,
        onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ): UpdateState = withContext(Dispatchers.IO) {
        val sha256Url = release.sha256SumsUrl
        if (sha256Url.isNullOrBlank()) {
            return@withContext UpdateState.Error(
                message = "Release ${release.tagName} is missing SHA256SUMS.txt",
                releaseUrl = release.htmlUrl,
            )
        }

        cleanupCachedApks()
        val dir = updatesDir.apply { mkdirs() }
        val apkFile = File(dir, release.apkFileName)

        try {
            val sumsContent = fetchText(url = sha256Url)
            downloadFile(
                url = release.apkDownloadUrl,
                targetFile = apkFile,
                onProgress = onProgress,
            )

            val verified = Sha256Verifier.verifyFile(
                file = apkFile,
                sha256SumsContent = sumsContent,
                expectedFileName = release.apkFileName,
            )
            if (!verified) {
                apkFile.delete()
                return@withContext UpdateState.Error(
                    message = "SHA-256 verification failed for ${release.apkFileName}",
                    releaseUrl = release.htmlUrl,
                )
            }

            if (canRequestPackageInstalls()) {
                UpdateState.ReadyToInstall(release = release, apkFile = apkFile)
            } else {
                UpdateState.NeedsInstallPermission(release = release, apkFile = apkFile)
            }
        } catch (e: CancellationException) {
            apkFile.delete()
            throw e
        } catch (e: Exception) {
            apkFile.delete()
            UpdateState.Error(
                message = "Download failed: ${e.message ?: "network error"}",
                releaseUrl = release.htmlUrl,
            )
        }
    }

    override fun canRequestPackageInstalls(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    override fun launchInstaller(apkFile: File): Boolean {
        if (!apkFile.isFile) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun openInstallPermissionSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun openReleaseInBrowser(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun cleanupCachedApks() {
        val dir = updatesDir
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.delete()
            }
        }
    }

    private fun fetchText(
        url: String,
        accept: String? = null,
    ): String {
        val connection = openConnection(url, accept)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun downloadFile(
        url: String,
        targetFile: File,
        onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val connection = openConnection(url, accept = "application/octet-stream")
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var downloaded = 0L
            onProgress(0L, totalBytes)

            connection.inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, totalBytes)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String, accept: String?): HttpURLConnection {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "Focus3TPMS/${BuildConfig.VERSION_NAME}")
            if (accept != null) {
                setRequestProperty("Accept", accept)
            }
        }
        return connection
    }

    companion object {
        private const val RELEASES_API_URL =
            "https://api.github.com/repos/dergachovda/focus3-tpms-info-app/releases?per_page=20"
        private const val RELEASES_PAGE_URL =
            "https://github.com/dergachovda/focus3-tpms-info-app/releases"
        private const val UPDATES_DIR_NAME = "apk_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
    }
}
