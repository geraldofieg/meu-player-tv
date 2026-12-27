package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.EpgEntry
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenInfoTest {
    private val zone = TimeZone.getTimeZone("America/Fortaleza")
    private val now = 1_798_402_380_000L // 27/12/2026 17:13 em Palmas

    @Test
    fun relogioTemDiaDataEHora() {
        assertTrue(ScreenInfo.clock(now, false, zone).startsWith("Domingo, 27/12/2026"))
        assertTrue(ScreenInfo.clock(now, false, zone).endsWith("17:13"))
    }

    @Test
    fun programaAtualESeguinte() {
        val atual = EpgEntry("Jogo", "", now - 1_000, now + 1_000)
        val depois = EpgEntry("Resumo", "", now + 1_000, now + 2_000)
        assertEquals(atual to depois, ScreenInfo.program(listOf(atual, depois), now))
        assertEquals("termina em 1h17", ScreenInfo.remaining(77 * 60_000L))
        assertEquals("termina em 5 min", ScreenInfo.remaining(5 * 60_000L))
    }

    @Test
    fun vencimentoAvisaQuandoEstaPerto() {
        val longe = ScreenInfo.expiry(now / 1000 + 78 * 86_400, now, zone)
        assertEquals("Assinatura vence em 15/03/2027 • faltam 78 dias" to false, longe)
        assertTrue(ScreenInfo.expiry(now / 1000 + 3 * 86_400, now, zone).second)
    }
}
