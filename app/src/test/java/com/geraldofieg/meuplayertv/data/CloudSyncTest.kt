package com.geraldofieg.meuplayertv.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudSyncTest {
    @Test
    fun favoritosVaoEVoltamIguais() {
        val state = mapOf("xtream:live:1" to (true to 1L), "xtream:movie:2" to (false to 500L))
        assertEquals(state, CloudSync.decodeFavorites(JSONObject(CloudSync.encodeFavorites(state).toString())))
    }

    @Test
    fun posicaoVaiEVoltaIgual() {
        val state = mapOf(
            "xtream:episode:3" to Progress(20_000, 90_000, 10, "xtream:series:9"),
            "xtream:movie:2" to Progress(0, 0, 20),
        )
        assertEquals(state, CloudSync.decodeProgress(JSONObject(CloudSync.encodeProgress(state).toString())))
    }

    @Test
    fun soMandaOQueForMaisNovoQueANuvem() {
        val local = mapOf("a" to (true to 1L), "b" to (false to 900L), "c" to (true to 5L))
        val remote = mapOf("a" to (true to 1L), "b" to (true to 500L))
        assertEquals(setOf("b", "c"), CloudSync.newer(local, remote) { it.second }.keys)
    }

    @Test
    fun codigoRecusaCaracteresProibidos() {
        assertEquals(true, CloudSync.validCode("abc123def456"))
        assertEquals(false, CloudSync.validCode("abc/123"))
        assertEquals(false, CloudSync.validCode("abc.123"))
    }
}
