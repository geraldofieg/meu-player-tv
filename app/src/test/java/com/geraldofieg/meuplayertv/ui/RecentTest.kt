package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.ContentKind
import com.geraldofieg.meuplayertv.model.TvContent
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTest {
    private fun movie(id: String, added: Long, group: String = "LANCAMENTOS") =
        TvContent(id = id, name = id, group = group, kind = ContentKind.MOVIE, added = added)

    @Test
    fun `mais novos primeiro, sem data e sem reel short ficam de fora`() {
        val list = listOf(movie("a", 10), movie("b", 30), movie("sem", 0), movie("curto", 99, "REEL SHORT - NOVIDADE"), movie("c", 20))
        assertEquals(listOf("b", "c", "a"), Recent.pick(list).map { it.id })
    }

    @Test
    fun `mostra no maximo 100`() {
        assertEquals(100, Recent.pick((1..150).map { movie("$it", it.toLong()) }).size)
    }
}
