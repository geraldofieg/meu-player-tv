package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.SourceType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamClientTest {
    @Test
    fun `monta endereco de stream escapando credenciais`() {
        val profile = Profile(
            name = "Teste",
            type = SourceType.XTREAM,
            serverUrl = "https://example.test:8443",
            username = "nome teste",
            password = "senha/segura",
        )

        val result = XtreamClient(OkHttpClient()).streamUrl(profile, "movie", 42, "MP4")

        assertEquals(
            "https://example.test:8443/movie/nome%20teste/senha%2Fsegura/42.mp4",
            result,
        )
    }

    @Test
    fun `usa category_ids quando category_id vem vazio`() {
        val categories = linkedMapOf("10" to "NETFLIX", "20" to "DISNEY")
        val item = org.json.JSONObject("""{"category_id":"","category_ids":[20]}""")

        assertEquals("DISNEY", XtreamClient(OkHttpClient()).categoryName(categories, item))
    }

    @Test
    fun `mantem a ordem do servidor e omite categorias vazias`() {
        val categories = linkedMapOf("1" to "TV ABERTA", "2" to "GLOBO", "3" to "VAZIA", "4" to "ESPORTES")
        val items = listOf("ESPORTES", "GLOBO", "TV ABERTA", "Sem categoria").mapIndexed { i, group ->
            com.geraldofieg.meuplayertv.model.TvContent(
                id = "x$i", name = "n$i", group = group,
                kind = com.geraldofieg.meuplayertv.model.ContentKind.LIVE,
            )
        }

        assertEquals(
            listOf("TV ABERTA", "GLOBO", "ESPORTES", "Sem categoria"),
            XtreamClient(OkHttpClient()).categoryOrder(categories, items),
        )
    }
}
