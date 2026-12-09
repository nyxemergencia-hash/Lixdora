package com.example

import com.example.data.remote.DoramasflixClient
import com.example.model.DoramaSummary
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DoramasflixRankingTest {

    @Test
    fun `buildRankedTopTen keeps doramas only, deduplicates slugs, and caps at 10`() {
        val mostViewed = listOf(
            DoramaSummary(slug = "goblin", title = "Goblin", posterUrl = "", contentType = "dorama"),
            DoramaSummary(slug = "train-to-busan", title = "Train to Busan", posterUrl = "", contentType = "pelicula"),
            DoramaSummary(slug = "vincenzo", title = "Vincenzo", posterUrl = "", contentType = "dorama")
        )
        val slides = listOf(
            DoramaSummary(slug = "vincenzo", title = "Vincenzo Dup", posterUrl = "", contentType = "dorama"),
            DoramaSummary(slug = "queen-of-tears", title = "La reina de las lágrimas", posterUrl = "", contentType = "dorama"),
            DoramaSummary(slug = "parasite", title = "Parasite", posterUrl = "", contentType = "pelicula")
        )
        val fallback = (1..15).map { idx ->
            DoramaSummary(slug = "dorama-$idx", title = "Dorama $idx", posterUrl = "", contentType = "dorama")
        }

        val topTen = DoramasflixClient.buildRankedTopTen(
            mostViewedDoramas = mostViewed,
            featuredSlides = slides,
            fallbackDoramas = fallback
        )

        assertEquals(10, topTen.size)
        assertTrue(topTen.none { it.contentType == "pelicula" })
        assertEquals(listOf("goblin", "vincenzo", "queen-of-tears"), topTen.take(3).map { it.slug })
        assertEquals(10, topTen.map { it.slug }.distinct().size)
    }

    @Test
    fun `parseGraphQlSummaryItems builds valid DoramaSummary list with TMDB posters and years`() {
        val json = JSONArray(
            """
            [
              {
                "slug": "squid-game",
                "name": "Squid Game",
                "name_es": "El juego del calamar",
                "first_air_date": "2021-09-17",
                "poster_path": "/dDlEmu3EZ0Pgg93K2SVNLCjCSvE.jpg",
                "backdrop_path": "/oaGvjB0DvdhXhOAuADfHb261ZHa.jpg",
                "isFinish": true
              },
              {
                "slug": "mr-fanboy",
                "name": "Mr. Fanboy",
                "name_es": "",
                "first_air_date": "2026-04-01",
                "poster_path": "",
                "poster": "https://example.com/poster.jpg",
                "isFinish": false
              }
            ]
            """.trimIndent()
        )

        val parsed = DoramasflixClient.parseGraphQlSummaryItems(json, "dorama")
        assertEquals(2, parsed.size)
        assertEquals("El juego del calamar", parsed[0].title)
        assertEquals("2021", parsed[0].year)
        assertEquals("Finalizado", parsed[0].badge)
        assertEquals("https://image.tmdb.org/t/p/w342/dDlEmu3EZ0Pgg93K2SVNLCjCSvE.jpg", parsed[0].posterUrl)
        assertEquals("Mr. Fanboy", parsed[1].title)
        assertEquals("En emisión", parsed[1].badge)
        assertEquals("https://example.com/poster.jpg", parsed[1].posterUrl)
    }
}
