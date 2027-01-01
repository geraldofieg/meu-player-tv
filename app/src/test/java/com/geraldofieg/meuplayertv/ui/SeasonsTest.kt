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
}
