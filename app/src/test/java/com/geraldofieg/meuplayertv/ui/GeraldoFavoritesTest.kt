package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GeraldoFavoritesTest {
    @Test
    fun `acha pelo nome sem ligar para maiusculas e espacos`() {
        val (ids, missing) = GeraldoFavorites.match(
            listOf("a" to "Sbt  SP HD+", "b" to "ESPN HD+", "c" to "ESPN HD+", "d" to "Outro"),
        )
        assertEquals(listOf("a", "b"), ids)
        assertEquals(GeraldoFavorites.NAMES.size - 2, missing.size)
    }

    @Test
    fun `lista tem os 25 canais das fotos`() {
        assertEquals(25, GeraldoFavorites.NAMES.size)
        assertEquals(25, GeraldoFavorites.NAMES.toSet().size)
    }
}
