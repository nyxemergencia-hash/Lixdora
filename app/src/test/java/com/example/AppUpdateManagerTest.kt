package com.example

import com.example.data.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateManagerTest {

    @Test
    fun `parseGitHubReleaseJson extracts version, build code, and apk download url`() {
        val sampleJson = """
            {
              "tag_name": "v1.3.0",
              "name": "Lixdora v1.3.0 (Build 4)",
              "body": "Mejoras de rendimiento y catálogo completo.",
              "html_url": "https://github.com/example/Lixdora/releases/tag/v1.3.0",
              "draft": false,
              "assets": [
                {
                  "name": "Lixdora-v1.3.0.apk.sha256",
                  "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.3.0/Lixdora-v1.3.0.apk.sha256"
                },
                {
                  "name": "Lixdora-v1.3.0.apk",
                  "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.3.0/Lixdora-v1.3.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseGitHubReleaseJson(sampleJson)
        assertNotNull(info)
        assertEquals("1.3.0", info?.versionName)
        assertEquals(4, info?.buildCode)
        assertEquals(
            "https://github.com/example/Lixdora/releases/download/v1.3.0/Lixdora-v1.3.0.apk",
            info?.preferredInstallUrl
        )
    }

    @Test
    fun `isUpdateAvailable compares semantic versions and build codes accurately`() {
        assertTrue(AppUpdateManager.isUpdateAvailable("1.3.0", 4, "1.2.0", 3))
        assertTrue(AppUpdateManager.isUpdateAvailable("1.2.0", 4, "1.2.0", 3))
        assertFalse(AppUpdateManager.isUpdateAvailable("1.2.0", 3, "1.2.0", 3))
        assertFalse(AppUpdateManager.isUpdateAvailable("1.1.0", 2, "1.2.0", 3))
    }

    @Test
    fun `parseGitHubReleasesArrayJson skips drafts and returns newest valid release`() {
        val arrayJson = """
            [
              {
                "tag_name": "v9.9.9",
                "name": "Borrador",
                "draft": true,
                "prerelease": false,
                "html_url": "https://github.com/example/Lixdora/releases/tag/v9.9.9"
              },
              {
                "tag_name": "v1.3.0",
                "name": "Lixdora v1.3.0 (Build 4)",
                "draft": false,
                "prerelease": true,
                "html_url": "https://github.com/example/Lixdora/releases/tag/v1.3.0",
                "assets": [
                  {
                    "name": "Lixdora-v1.3.0.apk",
                    "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.3.0/Lixdora-v1.3.0.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = AppUpdateManager.parseGitHubReleasesArrayJson(arrayJson)
        assertNotNull(parsed)
        assertEquals("1.3.0", parsed?.versionName)
        assertEquals(4, parsed?.buildCode)
        assertEquals(null, AppUpdateManager.parseGitHubReleasesArrayJson("[]"))
    }

    @Test
    fun `deriveWebReleasesUrl converts api endpoint to github web releases page`() {
        assertEquals(
            "https://github.com/lilyx/Lixdora/releases",
            AppUpdateManager.deriveWebReleasesUrl("https://api.github.com/repos/lilyx/Lixdora/releases/latest")
        )
        assertEquals(
            null,
            AppUpdateManager.deriveWebReleasesUrl("")
        )
    }
}
