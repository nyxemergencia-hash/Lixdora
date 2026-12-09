package com.example

import com.example.data.remote.DoramasflixClient
import com.example.model.DoramaSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
