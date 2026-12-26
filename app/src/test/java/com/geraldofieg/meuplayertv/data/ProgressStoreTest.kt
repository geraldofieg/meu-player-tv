package com.geraldofieg.meuplayertv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressStoreTest {
    private val hour = 3_600_000L

    @Test
    fun `oferece continuar so depois de 15 segundos e antes do fim`() {
        assertFalse(ProgressStore.shouldResume(Progress(10_000, 2 * hour, 0)))
        assertTrue(ProgressStore.shouldResume(Progress(20_000, 2 * hour, 0)))
        assertTrue(ProgressStore.shouldResume(Progress(hour, 2 * hour, 0)))
    }

    @Test
    fun `considera terminado quando falta menos de um minuto ou passou de 95 por cento`() {
        assertTrue(ProgressStore.isFinished(2 * hour - 30_000, 2 * hour))
        assertTrue(ProgressStore.isFinished((hour * 19) / 10, 2 * hour))
        assertFalse(ProgressStore.isFinished(hour, 2 * hour))
        assertFalse(ProgressStore.isFinished(hour, 0))
    }

    @Test
    fun `grava e le o progresso sem perder a serie do episodio`() {
        val original = Progress(65_000, 5_400_000, 123456, "xtream:series:9")

        assertEquals(original, ProgressStore.decode(ProgressStore.encode(original)))
        assertNull(ProgressStore.decode(ProgressStore.encode(original.copy(parentId = null)))?.parentId)
        assertNull(ProgressStore.decode("lixo"))
    }

    @Test
    fun `formata o tempo com ou sem horas`() {
        assertEquals("01:05", ProgressStore.format(65_000))
        assertEquals("1:02:15", ProgressStore.format(3_735_000))
    }
}
