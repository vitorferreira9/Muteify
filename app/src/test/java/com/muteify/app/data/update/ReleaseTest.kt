package com.muteify.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseTest {
    @Test
    fun versionCodeMatchesTheReleaseWorkflow() {
        assertEquals(10203, versionCodeOf("v1.2.3"))
        assertEquals(200, versionCodeOf("0.2.0"))
        assertNull(versionCodeOf("v1.2.3-beta.1"))
        assertNull(versionCodeOf("nightly"))
    }

    @Test
    fun releaseNeedsAnApkAndAStableTag() {
        val apk = GitHubAsset("Muteify-0.2.0.apk", "https://x/Muteify-0.2.0.apk", 9_000_000)
        val sum = GitHubAsset("Muteify-0.2.0.apk.sha256", "https://x/Muteify-0.2.0.apk.sha256")
        val release = GitHubRelease("v0.2.0", assets = listOf(apk, sum)).toRelease()!!
        assertEquals("0.2.0", release.version)
        assertEquals(200, release.versionCode)
        assertEquals(apk.downloadUrl, release.apkUrl)
        assertEquals(sum.downloadUrl, release.checksumUrl)

        assertNull(GitHubRelease("v0.2.0", assets = listOf(sum)).toRelease())
        assertNull(GitHubRelease("v0.2.0", prerelease = true, assets = listOf(apk)).toRelease())
    }

    @Test
    fun notesComeFromReleasePleaseBullets() {
        val body = """
            ## [0.2.0](https://github.com/o/r/compare/v0.1.0...v0.2.0) (2026-12-07)

            ### Features

            * **player:** update from GitHub releases ([abc1234](https://github.com/o/r/commit/abc1234))
            * synced lyrics
        """.trimIndent()
        assertEquals(listOf("player: update from GitHub releases", "synced lyrics"), releaseNotes(body))
    }

    @Test
    fun checksumIsTheFirstFieldOfSha256sum() {
        val hex = "a".repeat(64)
        assertEquals(hex, parseChecksum("$hex  Muteify-0.2.0.apk\n"))
        assertNull(parseChecksum("not a checksum"))
    }
}
