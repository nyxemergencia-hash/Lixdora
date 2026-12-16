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

    @Test
    fun `mergeEpisodeLists combines 8 initial SSR episodes with GraphQL episodes beyond episode 8`() {
        val fallbackPoster = "https://image.tmdb.org/t/p/w342/poster.jpg"
        val rscInitial = (1..8).map { ep ->
            com.example.model.EpisodeItem(
                id = "mi-dorama-1x$ep",
                slug = "mi-dorama-1x$ep",
                title = "Episodio $ep",
                seasonNumber = 1,
                episodeNumber = ep,
                stillUrl = fallbackPoster
            )
        }
        val gqlArray = JSONArray(
            """
            [
              {
                "_id": "ep8",
                "slug": "mi-dorama-1x8",
                "name": "Episode 8",
                "name_es": null,
                "episode_number": 8,
                "season_number": 1,
                "still_path": "/still8.jpg",
                "date_string": "2026-05-08"
              },
              {
                "_id": "ep9",
                "slug": "mi-dorama-1x9",
                "name": "Episode 9",
                "name_es": "Capítulo 9",
                "episode_number": 9,
                "season_number": 1,
                "still_path": null,
                "date_string": "2026-05-09"
              },
              {
                "_id": "ep16",
                "slug": "mi-dorama-1x16",
                "name": "Finale",
                "name_es": "Gran Final",
                "episode_number": 16,
                "season_number": 1,
                "still_path": "/still16.jpg",
                "date_string": "2026-05-16"
              }
            ]
            """.trimIndent()
        )

        val gqlParsed = DoramasflixClient.parseGraphQlEpisodesArray(
            items = gqlArray,
            doramaTitle = "Mi Dorama",
            fallbackStill = fallbackPoster,
            defaultSeasonNumber = 1
        )
        assertEquals(3, gqlParsed.size)
        assertEquals("Episode 8", gqlParsed[0].title)
        assertEquals(fallbackPoster, gqlParsed[1].stillUrl)

        val merged = DoramasflixClient.mergeEpisodeLists(
            primary = rscInitial,
            secondary = gqlParsed,
            fallbackStill = fallbackPoster
        )
        assertEquals(10, merged.size)
        assertEquals((1..9).toList() + listOf(16), merged.map { it.episodeNumber })
        assertEquals("https://image.tmdb.org/t/p/w342/still8.jpg", merged[7].stillUrl)
        assertEquals("Gran Final", merged.last().title)
    }
}
