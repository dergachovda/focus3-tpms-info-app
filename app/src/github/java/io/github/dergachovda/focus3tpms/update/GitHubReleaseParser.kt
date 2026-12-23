package io.github.dergachovda.focus3tpms.update

object GitHubReleaseParser {
    private data class ParsedAsset(
        val name: String,
        val downloadUrl: String,
    )

    fun findLatestUpdate(
        releasesJson: String,
        currentVersionName: String,
        includePreReleases: Boolean,
    ): UpdateRelease? {
        val currentVersion = AppVersion.parse(currentVersionName) ?: return null
        val root = SimpleJsonParser(releasesJson).parse() as? JsonValue.Arr ?: return null

        var bestVersion: AppVersion? = null
        var bestRelease: UpdateRelease? = null

        for (item in root.items) {
            val obj = item as? JsonValue.Obj ?: continue
            if (obj.bool("draft") == true) continue

            val tagName = obj.string("tag_name")?.trim().orEmpty()
            if (tagName.isEmpty()) continue

            val parsedVersion = AppVersion.parse(tagName) ?: continue
            val isPreRelease = (obj.bool("prerelease") == true) || parsedVersion.isPreRelease
            if (isPreRelease && !includePreReleases) continue
            if (parsedVersion <= currentVersion) continue

            val htmlUrl = obj.string("html_url")?.trim().orEmpty()
            if (htmlUrl.isEmpty()) continue

            val assets = obj.array("assets").orEmpty().mapNotNull { assetVal ->
                val assetObj = assetVal as? JsonValue.Obj ?: return@mapNotNull null
                val name = assetObj.string("name")?.trim().orEmpty()
                val url = assetObj.string("browser_download_url")?.trim().orEmpty()
                if (name.isEmpty() || url.isEmpty()) null else ParsedAsset(name, url)
            }

            val expectedApkName = "focus3-tpms-$tagName-release.apk"
            val apkAsset = assets.firstOrNull { it.name == expectedApkName }
                ?: assets.firstOrNull {
                    it.name.endsWith("-release.apk", ignoreCase = true) &&
                        !it.name.endsWith("-unsigned.apk", ignoreCase = true)
                }
                ?: continue

            val sha256Asset = assets.firstOrNull { it.name == "SHA256SUMS.txt" }
            val releaseNotes = obj.string("body").orEmpty().trim()

            if (bestVersion == null || parsedVersion > bestVersion) {
                bestVersion = parsedVersion
                bestRelease = UpdateRelease(
                    tagName = tagName,
                    versionName = tagName.removePrefix("v"),
                    isPreRelease = isPreRelease,
                    releaseNotes = releaseNotes,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkAsset.downloadUrl,
                    apkFileName = apkAsset.name,
                    sha256SumsUrl = sha256Asset?.downloadUrl,
                )
            }
        }

        return bestRelease
    }
}
