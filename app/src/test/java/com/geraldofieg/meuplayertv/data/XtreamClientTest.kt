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
    fun `le o EPG curto em ordem de horario`() {
        val root = org.json.JSONObject(
            """{"epg_listings":[
                {"title":"Novela","description":"","start_timestamp":"2000","stop_timestamp":"3000"},
                {"title":"Jornal","description":"Notícias","start_timestamp":"1000","stop_timestamp":"2000"}
            ]}"""
        )

        val epg = XtreamClient(OkHttpClient()).parseEpg(root)

        assertEquals(listOf("Jornal", "Novela"), epg.map { it.title })
        assertEquals(1_000_000L, epg.first().startMillis)
        assertEquals(2_000_000L, epg.first().endMillis)
    }

    @Test
    fun `le a ficha do filme e ignora campos vazios`() {
        val info = org.json.JSONObject(
            """{"plot":"Um espião.","genre":"Ação","releasedate":"2021-09-30","duration":"02:43:00",
                "rating":"7.3","cast":"Daniel Craig","director":"null","cover_big":"https://img.test/c.jpg"}"""
        )

        val details = XtreamClient(OkHttpClient()).parseDetails(info)

        assertEquals("Um espião.", details.plot)
        assertEquals("2021", details.year)
        assertEquals("", details.director)
        assertEquals("https://img.test/c.jpg", details.coverUrl)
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

    @Test
    fun `le o limite de conexoes da conta`() {
        val root = org.json.JSONObject("""{"user_info":{"auth":1,"max_connections":"1","active_cons":"0"}}""")
        val info = XtreamClient(OkHttpClient()).parseAccountInfo(root)
        assertEquals(1, info.maxConnections)
        assertEquals(0, info.activeConnections)
    }
}
