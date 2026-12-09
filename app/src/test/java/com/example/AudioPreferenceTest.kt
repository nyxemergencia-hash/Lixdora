package com.example

import android.util.Base64
import com.example.data.remote.DoramasflixClient
import com.example.model.VideoServer
import com.example.ui.screens.resolvePreferredServerIndex
import com.example.ui.screens.shouldBlockAdRequest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioPreferenceTest {

    private fun buildShortenerUrl(targetUrl: String, serverId: String): String {
        val header = Base64.encodeToString(
            """{"alg":"HS256","typ":"JWT"}""".toByteArray(),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val encodedLink = Base64.encodeToString(targetUrl.toByteArray(), Base64.NO_WRAP)
        val payloadJson = JSONObject()
            .put("link", encodedLink)
            .put("server", serverId)
            .toString()
        val payload = Base64.encodeToString(
            payloadJson.toByteArray(),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        return "https://embedshortener.co/e/$header.$payload.sig"
    }

    @Test
    fun `parseServersFromPayload detects spanish latino and castellano across JSON field orders`() {
        val subLink = buildShortenerUrl("https://primeload.co/embed/sub1", "4721")
        val latLink = buildShortenerUrl("https://doodstream.com/e/lat1", "7286")
        val castLink = buildShortenerUrl("https://upstream.to/embed-cast1.html", "91023")

        val payload = """
            [
              {"server":"4721","lang":"192","link":"$subLink"},
              {"link":"$latLink","lang":38,"server":"7286"},
              {"server":"91023","lang":"37","link":"$castLink"}
            ]
        """.trimIndent()

        val servers = DoramasflixClient.parseServersFromPayload(payload)
        assertEquals(3, servers.size)

        val subServer = servers.first { it.serverId == "4721" }
        val latServer = servers.first { it.serverId == "7286" }
        val castServer = servers.first { it.serverId == "91023" }

        assertFalse(subServer.isSpanish)
        assertTrue(latServer.isSpanish)
        assertEquals("Latino", latServer.languageLabel)
        assertTrue(castServer.isSpanish)
        assertEquals("Castellano", castServer.languageLabel)
    }

    @Test
    fun `resolvePreferredServerIndex selects spanish server when available and falls back to normal otherwise`() {
        val subFirst = VideoServer(
            serverId = "4721",
            serverName = "LixPlay HD",
            languageLabel = "Coreano • Sub",
            isSpanish = false,
            embedUrl = "https://primeload.co/embed/a",
            directPlayerUrl = "https://primeload.co/player/a",
            isPrimeload = true,
            priority = 1
        )
        val latSecond = VideoServer(
            serverId = "7286",
            serverName = "DoodStream",
            languageLabel = "Latino",
            isSpanish = true,
            embedUrl = "https://doodstream.com/e/b",
            directPlayerUrl = "https://doodstream.com/e/b",
            isPrimeload = false,
            priority = 2
        )

        // With Spanish configured and Latino server available -> picks Latino server (index 1)
        assertEquals(1, resolvePreferredServerIndex(listOf(subFirst, latSecond), "lat"))

        // With Spanish configured and NO Latino server available -> falls back to normal server (index 0)
        assertEquals(0, resolvePreferredServerIndex(listOf(subFirst), "lat"))

        // With Original Sub configured -> picks non-Spanish server (index 1)
        assertEquals(1, resolvePreferredServerIndex(listOf(latSecond, subFirst), "sub"))
        // With Original Sub configured and only Latino server available -> falls back to index 0
        assertEquals(0, resolvePreferredServerIndex(listOf(latSecond), "sub"))
    }

    @Test
    fun `parseServersFromPayload handles nested subtitles and direct embed urls`() {
        val shortenerUrl = buildShortenerUrl("https://primeload.co/embed/ep1", "4721")
        val rscPayload = """
            {"initialLinks":[
              {
                "server":"4721",
                "lang":13109,
                "subtitles":[{"language_code":"es","type":"vtt","url":"https://cdn.example.com/sub.vtt"}],
                "link":"$shortenerUrl"
              },
              {
                "server":"7286",
                "lang":38,
                "subtitles":[],
                "link":"https://doodstream.com/e/directlat123"
              }
            ]}
        """.trimIndent()

        val servers = DoramasflixClient.parseServersFromPayload(rscPayload)
        assertEquals(2, servers.size)

        val primary = servers.first { it.serverId == "4721" }
        assertTrue(primary.isPrimeload)
        assertEquals("https://primeload.co/player/ep1", primary.directPlayerUrl)
        assertFalse(primary.isSpanish)

        val directLat = servers.first { it.serverId == "7286" }
        assertTrue(directLat.isSpanish)
        assertEquals("Latino", directLat.languageLabel)
        assertEquals("https://doodstream.com/e/directlat123", directLat.directPlayerUrl)
    }

    @Test
    fun `shouldBlockAdRequest blocks ad hosts popup paths and external ad iframes while preserving video streams`() {
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://www.profitablecpmrate.com/abc/invoke.js",
                host = "www.profitablecpmrate.com",
                encodedPath = "/abc/invoke.js",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "voe.sx"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://voe.sx/js/popunder.js",
                host = "voe.sx",
                encodedPath = "/js/popunder.js",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "voe.sx"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://randompromo.xyz/widget/promo-card",
                host = "randompromo.xyz",
                encodedPath = "/widget/promo-card",
                isForMainFrame = false,
                acceptHeader = "text/html,application/xhtml+xml",
                serverHost = "doodstream.com"
            )
        )
        assertFalse(
            shouldBlockAdRequest(
                urlString = "https://cdn123.examplecdn.net/hls/master.m3u8",
                host = "cdn123.examplecdn.net",
                encodedPath = "/hls/master.m3u8",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "primeload.co"
            )
        )
        assertFalse(
            shouldBlockAdRequest(
                urlString = "https://primeload.co/player/abc123",
                host = "primeload.co",
                encodedPath = "/player/abc123",
                isForMainFrame = false,
                acceptHeader = "text/html",
                serverHost = "primeload.co"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://doodstream.com/pfe/current/tag.min.js?z=12345",
                host = "doodstream.com",
                encodedPath = "/pfe/current/tag.min.js",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "doodstream.com"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://cdn.example.net/ntfc.php?p=999",
                host = "cdn.example.net",
                encodedPath = "/ntfc.php",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "doodstream.com"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://glizauvo.net/400/777777",
                host = "glizauvo.net",
                encodedPath = "/400/777777",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "doodstream.com"
            )
        )
        assertTrue(
            shouldBlockAdRequest(
                urlString = "https://mondiad.com/inpage.js",
                host = "mondiad.com",
                encodedPath = "/inpage.js",
                isForMainFrame = false,
                acceptHeader = "*/*",
                serverHost = "doodstream.com"
            )
        )
    }
}

