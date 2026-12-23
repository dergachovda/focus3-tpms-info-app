package io.github.dergachovda.focus3tpms.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {

    private val sampleReleasesJson = """
        [
          {
            "tag_name": "v1.2.0",
            "draft": true,
            "prerelease": false,
            "html_url": "https://github.com/dergachovda/focus3-tpms-info-app/releases/tag/v1.2.0",
            "body": "Draft release should be ignored",
            "assets": [
              {
                "name": "focus3-tpms-v1.2.0-release.apk",
                "browser_download_url": "https://example.com/v1.2.0.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://example.com/v1.2.0-sums.txt"
              }
            ]
          },
          {
            "tag_name": "v1.1.0rc2",
            "draft": false,
            "prerelease": true,
            "html_url": "https://github.com/dergachovda/focus3-tpms-info-app/releases/tag/v1.1.0rc2",
            "body": "Release candidate 2",
            "assets": [
              {
                "name": "focus3-tpms-v1.1.0rc2-debug.apk",
                "browser_download_url": "https://example.com/v1.1.0rc2-debug.apk"
              },
              {
                "name": "focus3-tpms-v1.1.0rc2-release.apk",
                "browser_download_url": "https://example.com/v1.1.0rc2-release.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://example.com/v1.1.0rc2-sums.txt"
              }
            ]
          },
          {
            "tag_name": "v1.0.1",
            "draft": false,
            "prerelease": false,
            "html_url": "https://github.com/dergachovda/focus3-tpms-info-app/releases/tag/v1.0.1",
            "body": "Stable patch release",
            "assets": [
              {
                "name": "focus3-tpms-v1.0.1-release.apk",
                "browser_download_url": "https://example.com/v1.0.1-release.apk"
              },
              {
                "name": "SHA256SUMS.txt",
                "browser_download_url": "https://example.com/v1.0.1-sums.txt"
              }
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun selectsLatestStableWhenPreReleasesDisabled() {
        val update = GitHubReleaseParser.findLatestUpdate(
            releasesJson = sampleReleasesJson,
            currentVersionName = "1.0.0",
            includePreReleases = false,
        )

        assertNotNull(update)
        assertEquals("v1.0.1", update!!.tagName)
        assertEquals("1.0.1", update.versionName)
        assertFalse(update.isPreRelease)
        assertEquals("focus3-tpms-v1.0.1-release.apk", update.apkFileName)
        assertEquals("https://example.com/v1.0.1-sums.txt", update.sha256SumsUrl)
    }

    @Test
    fun selectsPreReleaseWhenEnabledAndNewer() {
        val update = GitHubReleaseParser.findLatestUpdate(
            releasesJson = sampleReleasesJson,
            currentVersionName = "1.1.0dev1",
            includePreReleases = true,
        )

        assertNotNull(update)
        assertEquals("v1.1.0rc2", update!!.tagName)
        assertTrue(update.isPreRelease)
        assertEquals("https://example.com/v1.1.0rc2-release.apk", update.apkDownloadUrl)
    }

    @Test
    fun returnsNullWhenAlreadyOnLatest() {
        val update = GitHubReleaseParser.findLatestUpdate(
            releasesJson = sampleReleasesJson,
            currentVersionName = "1.1.0rc2",
            includePreReleases = true,
        )

        assertNull(update)
    }

    @Test
    fun ignoresUnsignedFallbackWhenNoSignedReleaseAssetExists() {
        val unsignedOnlyJson = """
            [
              {
                "tag_name": "v2.0.0",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/dergachovda/focus3-tpms-info-app/releases/tag/v2.0.0",
                "body": "",
                "assets": [
                  {
                    "name": "focus3-tpms-v2.0.0-release-unsigned.apk",
                    "browser_download_url": "https://example.com/v2.0.0-unsigned.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val update = GitHubReleaseParser.findLatestUpdate(
            releasesJson = unsignedOnlyJson,
            currentVersionName = "1.0.0",
            includePreReleases = false,
        )

        assertNull(update)
    }
}
