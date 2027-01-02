package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.ContentKind
import com.geraldofieg.meuplayertv.model.TvContent
import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonsTest {
    private fun episode(id: String, season: Int) =
        TvContent(id = id, name = id, group = "Temporada $season • Episódio 1", kind = ContentKind.EPISODE)

    private val episodes = listOf(episode("a", 1), episode("b", 2), episode("c", 3))

    @Test
    fun readsSeasonNumber() {
        assertEquals("2", Seasons.of(episodes[1]))
        assertEquals("Temp. 2", Seasons.label("2"))
        assertEquals("Especiais", Seasons.label("0"))
    }

    @Test
    fun opensOnLastTouchedEpisode() {
        assertEquals("a", Seasons.start(episodes, emptyMap())?.id)
        assertEquals("c", Seasons.start(episodes, mapOf("b" to 10L, "c" to 20L, "x" to 99L))?.id)
    }

    @Test
    fun skipsWatchedEpisodes() {
        assertEquals("c", Seasons.start(episodes, emptyMap(), setOf("a", "b"))?.id)
        assertEquals("b", Seasons.start(episodes, mapOf("a" to 5L), setOf("a"))?.id)
        assertEquals("c", Seasons.start(episodes, emptyMap(), setOf("a", "b", "c"))?.id)
        assertEquals(0.5f, Seasons.share(episodes.take(2), setOf("a")))
    }

    @Test
    fun initialMarksOnlyForThatSeries() {
        val list = listOf(episode("a", 1), episode("e", 5), episode("f", 6),
            TvContent(id = "g", name = "g", group = "Temporada 6 • Episódio 2", kind = ContentKind.EPISODE))
        assertEquals(listOf("a", "e", "f"), Seasons.initialWatched("Emily em Paris", list))
        assertEquals(emptyList<String>(), Seasons.initialWatched("Outra série", list))
    }
}
