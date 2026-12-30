package com.example.quicknote.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsNumerically() {
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("1.4.1", "v1.5.0"))
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("1.9.0", "v1.10.0"))
        assertTrue(GitHubAppUpdateChecker.isNewerVersion("1.5", "v1.5.1"))
        assertFalse(GitHubAppUpdateChecker.isNewerVersion("1.5.0", "v1.5.0"))
        assertFalse(GitHubAppUpdateChecker.isNewerVersion("1.6.0", "v1.5.0"))
    }

    @Test
    fun parsesReleaseJsonAndFindsApkAsset() {
        val json = """
            {
              "tag_name": "v1.6.0",
              "html_url": "https://github.com/vishustp/quicknote-android/releases/tag/v1.6.0",
              "body": "Bug fixes and improvements",
              "assets": [
                {
                  "name": "notes.txt",
                  "browser_download_url": "https://example.com/notes.txt"
                },
                {
                  "name": "QuickNote-v1.6.0.apk",
                  "browser_download_url": "https://example.com/QuickNote-v1.6.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubAppUpdateChecker.parseReleaseJson(json, currentVersion = "1.5.0")
        assertNotNull(info)
        assertEquals("1.6.0", info?.versionName)
        assertEquals("https://example.com/QuickNote-v1.6.0.apk", info?.apkUrl)
        assertEquals("Bug fixes and improvements", info?.notes)
    }

    @Test
    fun returnsNullWhenAlreadyOnLatestVersion() {
        val json = """
            {
              "tag_name": "v1.5.0",
              "html_url": "https://github.com/vishustp/quicknote-android/releases/tag/v1.5.0",
              "body": "Current release",
              "assets": []
            }
        """.trimIndent()

        assertNull(GitHubAppUpdateChecker.parseReleaseJson(json, currentVersion = "1.5.0"))
    }
}
