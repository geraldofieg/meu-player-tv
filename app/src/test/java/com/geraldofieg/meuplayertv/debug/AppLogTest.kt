package com.geraldofieg.meuplayertv.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppLogTest {
    @Test
    fun `esconde usuario e senha em enderecos de consulta`() {
        val result = AppLog.redact("GET http://x.test/player_api.php?username=fulano&password=segredo&action=get_vod_streams")

        assertFalse(result.contains("fulano"))
        assertFalse(result.contains("segredo"))
        assertEquals(true, result.contains("action=get_vod_streams"))
    }

    @Test
    fun `esconde usuario e senha em enderecos de reproducao`() {
        val result = AppLog.redact("falhou http://x.test:8080/movie/fulano/segredo/123.mp4")

        assertEquals("falhou http://x.test:8080/movie/***/***/123.mp4", result)
    }
}
