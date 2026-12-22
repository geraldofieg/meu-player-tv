package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.ContentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {
    @Test
    fun `separa canais filmes e series pelas categorias`() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-name="Canal Público" group-title="TV aberta",Canal Público
            https://example.test/live.m3u8
            #EXTINF:-1 tvg-name="Filme Livre" group-title="Filmes",Filme Livre
            https://example.test/movie.mp4
            #EXTINF:-1 tvg-name="Programa S01E02" group-title="Séries",Programa S01E02
            https://example.test/episode.mp4
        """.trimIndent()

        val catalog = M3uParser().parse(playlist)

        assertEquals("Canal Público", catalog.live.single().name)
        assertEquals("Filme Livre", catalog.movies.single().name)
        assertEquals("Programa S01E02", catalog.series.single().name)
    }

    @Test
    fun `ignora enderecos que nao sao http`() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1,Arquivo local
            file:///sdcard/video.mp4
        """.trimIndent()

        assertTrue(M3uParser().parse(playlist).all().isEmpty())
    }

    @Test
    fun `reconhece arquivo de video como filme`() {
        assertEquals(ContentKind.MOVIE, M3uParser().classify("Título", "Catálogo", "https://example.test/1.mkv"))
    }
}
