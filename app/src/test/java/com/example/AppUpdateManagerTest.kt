package com.example

import com.example.data.update.AppUpdateManager
import com.example.data.update.UpdateCheckResult
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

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
        assertTrue(AppUpdateManager.isUpdateAvailable("1.2.1", 3, "1.2.0", 3))
        assertTrue(AppUpdateManager.isUpdateAvailable("1.2.2", 3, "1.2.1", 3))
        assertTrue(AppUpdateManager.isUpdateAvailable("1.2.0", 4, "1.2.0", 3))
        assertTrue(AppUpdateManager.isUpdateAvailable("release-1.2.1", 0, "1.2.0", 3))
        assertFalse(AppUpdateManager.isUpdateAvailable("1.2.1", 3, "1.2.1", 3))
        assertFalse(AppUpdateManager.isUpdateAvailable("1.1.0", 2, "1.2.0", 3))
    }

    @Test
    fun `parseGitHubReleasesArrayJson skips drafts and picks highest version regardless of order`() {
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
                "tag_name": "v1.2.0",
                "name": "Lixdora v1.2.0 (Build 3)",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Lixdora-v1.2.0.apk",
                    "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.2.0/Lixdora-v1.2.0.apk"
                  }
                ]
              },
              {
                "tag_name": "android-release-1.2.2",
                "name": "Lixdora v1.2.2 (Compilación 3)",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Lixdora-v1.2.2.apk",
                    "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.2.2/Lixdora-v1.2.2.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.2.1",
                "name": "Lixdora v1.2.1 (Build 3)",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Lixdora-v1.2.1.apk",
                    "browser_download_url": "https://github.com/example/Lixdora/releases/download/v1.2.1/Lixdora-v1.2.1.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = AppUpdateManager.parseGitHubReleasesArrayJson(arrayJson)
        assertNotNull(parsed)
        assertEquals("1.2.2", parsed?.versionName)
        assertEquals(3, parsed?.buildCode)
        assertEquals(null, AppUpdateManager.parseGitHubReleasesArrayJson("[]"))
    }

    @Test
    fun `parseGitHubReleaseJson ignores releases without direct apk asset`() {
        val noApkJson = """
            {
              "tag_name": "v1.3.0",
              "name": "Lixdora v1.3.0 (Build 4)",
              "html_url": "https://github.com/example/Lixdora/releases/tag/v1.3.0",
              "draft": false,
              "assets": []
            }
        """.trimIndent()

        assertEquals(null, AppUpdateManager.parseGitHubReleaseJson(noApkJson))
    }

    @Test
    fun `parseGitHubReleaseJson supports direct custom update json manifest`() {
        val customJson = """
            {
              "versionName": "1.4.0",
              "buildCode": 5,
              "releaseNotes": "Actualización directa",
              "apkUrl": "https://cdn.example.com/lixdora/Lixdora-v1.4.0.apk"
            }
        """.trimIndent()

        val parsed = AppUpdateManager.parseGitHubReleaseJson(customJson)
        assertNotNull(parsed)
        assertEquals("1.4.0", parsed?.versionName)
        assertEquals(5, parsed?.buildCode)
        assertEquals("https://cdn.example.com/lixdora/Lixdora-v1.4.0.apk", parsed?.preferredInstallUrl)
    }

    @Test
    fun `normalizeEndpointUrl maps github web urls to releases api`() {
        assertEquals(
            "https://api.github.com/repos/lilyx/Lixdora/releases?per_page=30",
            AppUpdateManager.normalizeEndpointUrl("https://github.com/lilyx/Lixdora/releases/latest")
        )
        assertEquals(
            "https://api.github.com/repos/lilyx/Lixdora/releases?per_page=30",
            AppUpdateManager.normalizeEndpointUrl("https://github.com/lilyx/Lixdora")
        )
    }

    @Test
    fun `checkForUpdate detects 1_2_1 from releases array when current version is 1_2_0`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val payload = """
            [
              {
                "tag_name": "v1.2.0",
                "name": "Lixdora v1.2.0 (Build 3)",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Lixdora-v1.2.0.apk",
                    "browser_download_url": "https://cdn.example.com/Lixdora-v1.2.0.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.2.1",
                "name": "Lixdora v1.2.1 (Build 3)",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "Lixdora-v1.2.1.apk",
                    "browser_download_url": "https://cdn.example.com/Lixdora-v1.2.1.apk"
                  }
                ]
              }
            ]
        """.trimIndent().toByteArray()

        server.createContext("/repos/test/Lixdora/releases") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()

        try {
            val url = "http://127.0.0.1:${server.address.port}/repos/test/Lixdora/releases?per_page=30"
            val result = AppUpdateManager.checkForUpdate(
                endpointUrl = url,
                currentVersionName = "1.2.0",
                currentVersionCode = 3
            )
            assertTrue(result is UpdateCheckResult.UpdateAvailable)
            val available = result as UpdateCheckResult.UpdateAvailable
            assertEquals("1.2.1", available.info.versionName)
            assertEquals(3, available.info.buildCode)
            assertEquals("https://cdn.example.com/Lixdora-v1.2.1.apk", available.info.apkDownloadUrl)
        } finally {
            server.stop(0)
        }
    }
}
