package com.maya.sentinel

import com.maya.sentinel.data.MayaAppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MayaAppUpdaterTest {

    @Test
    fun compareVersions_handlesPrefixesMultiDigitBuildAndPrerelease() {
        assertEquals(0, MayaAppUpdater.compareVersions("v4.1.0", "4.1.0"))
        assertEquals(0, MayaAppUpdater.compareVersions("V4.1.0+build.42", "4.1"))
        assertTrue(MayaAppUpdater.isNewerVersion("v4.10.0", "4.2.9"))
        assertTrue(MayaAppUpdater.isNewerVersion("4.1.1", "4.1.0"))
        assertTrue(MayaAppUpdater.isNewerVersion("5.0.0", "4.99.99"))
        assertFalse(MayaAppUpdater.isNewerVersion("4.0.9", "4.1.0"))
        assertFalse(MayaAppUpdater.isNewerVersion("4.1.0", "4.1.0"))
        assertTrue(MayaAppUpdater.isNewerVersion("4.2.0", "4.2.0-beta.1"))
        assertFalse(MayaAppUpdater.isNewerVersion("4.2.0-alpha.1", "4.2.0"))
        assertTrue(MayaAppUpdater.isNewerVersion("4.2.0-beta.2", "4.2.0-beta.1"))
        assertTrue(MayaAppUpdater.isNewerVersion("4.2.0-beta.10", "4.2.0-beta.2"))
    }

    @Test
    fun isTrustedGitHubUrl_allowsOnlyHttpsGitHubHosts() {
        assertTrue(MayaAppUpdater.isTrustedGitHubUrl("https://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.1.0/app.apk"))
        assertTrue(MayaAppUpdater.isTrustedGitHubUrl("https://api.github.com/repos/Manindra-Roy/MayaTheSensor/releases/latest"))
        assertTrue(MayaAppUpdater.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/12345"))
        assertTrue(MayaAppUpdater.isTrustedGitHubUrl("https://uploads.github.com/asset"))

        assertFalse(MayaAppUpdater.isTrustedGitHubUrl("http://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.1.0/app.apk"))
        assertFalse(MayaAppUpdater.isTrustedGitHubUrl("https://evil-github.com/app.apk"))
        assertFalse(MayaAppUpdater.isTrustedGitHubUrl("https://github.com.evil.com/app.apk"))
        assertFalse(MayaAppUpdater.isTrustedGitHubUrl("https://example.com/maya.apk"))
        assertFalse(MayaAppUpdater.isTrustedGitHubUrl("https://user:pass@github.com/app.apk"))
        assertFalse(MayaAppUpdater.isTrustedGitHubUrl(""))
    }

    @Test
    fun parseLatestReleaseJson_selectsReleaseApkAndChecksums() {
        val json = """
            {
              "tag_name": "v4.2.0",
              "name": "M.A.Y.A. Sentinel AI v4.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Manindra-Roy/MayaTheSensor/releases/tag/v4.2.0",
              "published_at": "2026-12-30T12:00:00Z",
              "body": "Bug fixes and improvements",
              "assets": [
                {
                  "name": "maya-sentinel-v4.2.0-debug.apk",
                  "size": 5000000,
                  "browser_download_url": "https://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.2.0/maya-sentinel-v4.2.0-debug.apk"
                },
                {
                  "name": "maya-sentinel-v4.2.0-release.apk",
                  "size": 1950000,
                  "browser_download_url": "https://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.2.0/maya-sentinel-v4.2.0-release.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 280,
                  "browser_download_url": "https://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.2.0/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val release = MayaAppUpdater.parseLatestReleaseJson(json)
        assertNotNull(release)
        release!!
        assertEquals("v4.2.0", release.tagName)
        assertEquals("4.2.0", release.versionName)
        assertEquals("maya-sentinel-v4.2.0-release.apk", release.apkFileName)
        assertEquals(1950000L, release.apkSizeBytes)
        assertEquals("Bug fixes and improvements", release.releaseNotes)
        assertEquals(
            "https://github.com/Manindra-Roy/MayaTheSensor/releases/download/v4.2.0/SHA256SUMS.txt",
            release.checksumAssetUrl
        )
    }

    @Test
    fun parseLatestReleaseJson_ignoresDraftPrereleaseUntrustedAndMissingApk() {
        val draftJson = """
            {"tag_name":"v4.2.0","draft":true,"prerelease":false,"assets":[{"name":"app.apk","browser_download_url":"https://github.com/a/b/app.apk"}]}
        """.trimIndent()
        assertNull(MayaAppUpdater.parseLatestReleaseJson(draftJson))

        val preJson = """
            {"tag_name":"v4.2.0-rc1","draft":false,"prerelease":true,"assets":[{"name":"app.apk","browser_download_url":"https://github.com/a/b/app.apk"}]}
        """.trimIndent()
        assertNull(MayaAppUpdater.parseLatestReleaseJson(preJson))

        val untrustedJson = """
            {"tag_name":"v4.2.0","draft":false,"prerelease":false,"assets":[{"name":"app-release.apk","browser_download_url":"https://evil.example/app-release.apk"}]}
        """.trimIndent()
        assertNull(MayaAppUpdater.parseLatestReleaseJson(untrustedJson))

        val noApkJson = """
            {"tag_name":"v4.2.0","draft":false,"prerelease":false,"assets":[{"name":"firmware.bin","browser_download_url":"https://github.com/a/b/firmware.bin"}]}
        """.trimIndent()
        assertNull(MayaAppUpdater.parseLatestReleaseJson(noApkJson))
    }

    @Test
    fun parseSha256ForAsset_handlesStandardStarredBomAndInvalidLines() {
        val hashA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val hashB = "ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789"
        val content = "\uFEFF$hashA  maya-sentinel-v4.1.0-release.apk\n" +
            "$hashB *dist/other-file.apk\n" +
            "not-a-hash  broken.apk\n"

        assertEquals(hashA, MayaAppUpdater.parseSha256ForAsset(content, "maya-sentinel-v4.1.0-release.apk"))
        assertEquals(hashB.lowercase(), MayaAppUpdater.parseSha256ForAsset(content, "other-file.apk"))
        assertNull(MayaAppUpdater.parseSha256ForAsset(content, "missing.apk"))
        assertNull(MayaAppUpdater.parseSha256ForAsset(content, "broken.apk"))
    }
}
