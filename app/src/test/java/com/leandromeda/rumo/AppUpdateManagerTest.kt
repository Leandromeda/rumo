package com.leandromeda.rumo

import com.leandromeda.rumo.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun isNewerVersion_comparesSemverNumerically() {
        assertTrue(AppUpdateManager.isNewerVersion("v1.6.1", "1.6.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.10.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0.0", "1.99.99"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.6.0", "1.6.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.6.0", "1.6.0-debug"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.5.9", "1.6.0"))
    }

    @Test
    fun parseLatestReleaseJson_extractsTagAndApkAsset() {
        val sample = """
            {
              "tag_name": "v1.7.0",
              "name": "Rumo v1.7.0",
              "html_url": "https://github.com/Leandromeda/rumo/releases/tag/v1.7.0",
              "body": "Melhorias diversas",
              "assets": [
                {
                  "name": "Rumo-v1.7.0-apk.zip",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/Leandromeda/rumo/releases/download/v1.7.0/Rumo-v1.7.0-apk.zip"
                },
                {
                  "name": "Rumo-v1.7.0.apk",
                  "size": 45000000,
                  "browser_download_url": "https://github.com/Leandromeda/rumo/releases/download/v1.7.0/Rumo-v1.7.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseLatestReleaseJson(sample)
        assertNotNull(parsed)
        assertEquals("v1.7.0", parsed!!.tagName)
        assertEquals("1.7.0", parsed.versionName)
        assertEquals("Rumo-v1.7.0.apk", parsed.apkFileName)
        assertEquals(45_000_000L, parsed.apkSizeBytes)
        assertTrue(parsed.apkDownloadUrl!!.endsWith("Rumo-v1.7.0.apk"))
    }
}
