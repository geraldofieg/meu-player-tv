package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveQueueTest {
    private val list = listOf(
        LiveChannel("a", "Anhanguera", "u1"),
        LiveChannel("b", "SBT", "u2"),
        LiveChannel("c", "Band", "u3"),
    )

    @Test
    fun `anda para o proximo e o anterior dando a volta`() {
        LiveQueue.set(list, "b")
        assertEquals("c", LiveQueue.move(1)?.id)
        assertEquals("a", LiveQueue.move(1)?.id)
        assertEquals("c", LiveQueue.move(-1)?.id)
        assertEquals("c", LiveQueue.lastWatchedId)
    }

    @Test
    fun `ultimo canal so conta quem foi visto por 10 segundos e vai e volta`() {
        LiveQueue.forget()
        LiveQueue.set(list, "a")
        LiveQueue.watching(LiveQueue.current(), 0)
        assertNull(LiveQueue.previous())
        // Passou por "b" rapidinho e ficou em "c": o último é "a".
        LiveQueue.watching(LiveQueue.move(1), 20_000)
        LiveQueue.watching(LiveQueue.move(1), 21_000)
        assertEquals("a", LiveQueue.previous()?.channel?.id)
        // OK, OK vai para "a"; OK, OK de novo volta para "c".
        LiveQueue.watching(LiveQueue.jumpTo(LiveQueue.previous()!!), 40_000)
        assertEquals("c", LiveQueue.previous()?.channel?.id)
        LiveQueue.watching(LiveQueue.jumpTo(LiveQueue.previous()!!), 42_000)
        assertEquals("a", LiveQueue.previous()?.channel?.id)
    }

    @Test
    fun `as setas seguem a lista do canal para onde voltou e adulto nao e guardado`() {
        LiveQueue.forget()
        LiveQueue.set(list, "b")
        LiveQueue.watching(LiveQueue.current(), 0)
        LiveQueue.watching(null, 15_000)
        LiveQueue.set(listOf(LiveChannel("x", "Adulto", "u9", adult = true)), "x")
        LiveQueue.watching(LiveQueue.current(), 16_000)
        LiveQueue.watching(null, 60_000)
        LiveQueue.set(listOf(LiveChannel("d", "ESPN", "u4")), "d")
        assertEquals("b", LiveQueue.previous()?.channel?.id)
        LiveQueue.jumpTo(LiveQueue.previous()!!)
        assertEquals("c", LiveQueue.move(1)?.id)
    }
}
