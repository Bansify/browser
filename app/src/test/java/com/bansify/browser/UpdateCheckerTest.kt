package com.bansify.browser

import com.bansify.browser.updater.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Runs under Robolectric because [UpdateChecker.parseLatestRelease] uses `org.json.JSONObject`,
 * whose methods are stubs that throw in plain JVM unit tests ("Method ... not mocked").
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateCheckerTest {

    @Test
    fun `newer patch version wins`() {
        assertEquals(1, UpdateChecker.compareVersions("1.0.153", "1.0.152"))
        assertEquals(-1, UpdateChecker.compareVersions("1.0.151", "1.0.152"))
    }

    @Test
    fun `equal versions compare to zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0.152", "1.0.152"))
    }

    @Test
    fun `numeric order beats string order`() {
        // "1.0.99" must be older than "1.0.100" even though "99" sorts after "100" as text.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.99", "1.0.100"))
    }

    @Test
    fun `missing segments are treated as zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0", "1.0.0"))
        assertEquals(1, UpdateChecker.compareVersions("1.1", "1.0.9"))
    }

    @Test
    fun `pre-release suffix is older than the final release of the same numbers`() {
        // A beta user must still be offered the final 1.0.152.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.152", "1.0.152-beta"))
        assertEquals(0, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152-beta"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.153-rc1", "1.0.152-beta"))
    }

    @Test
    fun `parseLatestRelease selects Release APK for release build and Debug APK for debug build and ignores AAB`() {
        val sampleJson = """
            {
              "tag_name": "v1.0.221",
              "html_url": "https://github.com/Bansify/browser/releases/tag/v1.0.221",
              "body": "## What's Changed\n- Solid native update checker\n- YouTube ad block improvements",
              "published_at": "2026-12-08T12:00:00Z",
              "assets": [
                {
                  "name": "BansifyBrowser-v1.0.221-PlayStore.aab",
                  "browser_download_url": "https://github.com/Bansify/browser/releases/download/v1.0.221/BansifyBrowser-v1.0.221-PlayStore.aab",
                  "size": 18000000
                },
                {
                  "name": "BansifyBrowser-v1.0.221-Debug.apk",
                  "browser_download_url": "https://github.com/Bansify/browser/releases/download/v1.0.221/BansifyBrowser-v1.0.221-Debug.apk",
                  "size": 24000000
                },
                {
                  "name": "BansifyBrowser-v1.0.221-Release.apk",
                  "browser_download_url": "https://github.com/Bansify/browser/releases/download/v1.0.221/BansifyBrowser-v1.0.221-Release.apk",
                  "size": 16500000
                }
              ]
            }
        """.trimIndent()

        val releaseVariant = UpdateChecker.parseLatestRelease(
            rawJson = sampleJson,
            currentVersion = "1.0.0",
            isDebugBuild = false
        )
        org.junit.Assert.assertNotNull(releaseVariant)
        assertEquals("1.0.221", releaseVariant!!.versionName)
        assertEquals(221, releaseVariant.versionCode)
        assertEquals("BansifyBrowser-v1.0.221-Release.apk", releaseVariant.assetName)
        assertEquals(false, releaseVariant.isDebugAsset)
        assertEquals(16500000L, releaseVariant.sizeBytes)

        val debugVariant = UpdateChecker.parseLatestRelease(
            rawJson = sampleJson,
            currentVersion = "1.0.0",
            isDebugBuild = true
        )
        org.junit.Assert.assertNotNull(debugVariant)
        assertEquals("1.0.221", debugVariant!!.versionName)
        assertEquals("BansifyBrowser-v1.0.221-Debug.apk", debugVariant.assetName)
        assertEquals(true, debugVariant.isDebugAsset)
        assertEquals(24000000L, debugVariant.sizeBytes)
    }
}
