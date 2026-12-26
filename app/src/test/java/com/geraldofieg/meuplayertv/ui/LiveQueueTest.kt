package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertEquals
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
}
