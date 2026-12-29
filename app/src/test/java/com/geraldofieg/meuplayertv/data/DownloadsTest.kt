package com.geraldofieg.meuplayertv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsTest {
    @Test
    fun nomeDoArquivoNaoLevaUsuarioNemSenha() {
        val name = Downloads.fileName("xtream:movie:10", "http://servidor/movie/usuario/senha/10.mkv")
        assertTrue(name.startsWith("xtream_movie_10_"))
        assertTrue(name.endsWith(".mkv"))
        assertNotEquals(name, Downloads.fileName("xtream:movie:11", "http://servidor/movie/usuario/senha/11.mkv"))
    }

    @Test
    fun tamanhoEmPortugues() {
        assertEquals("1,8 GB", Downloads.size(1_800_000_000))
        assertEquals("600 MB", Downloads.size(600_000_000))
    }

    @Test
    fun guardaERecuperaALista() {
        val items = listOf(Download("a", "Filme", "Dublado", "http://x/1.mp4", "a.mp4", managerId = 5))
        assertEquals(items, Downloads.decode(Downloads.encode(items)))
        assertEquals(emptyList<Download>(), Downloads.decode("lixo"))
    }
}
