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
}
