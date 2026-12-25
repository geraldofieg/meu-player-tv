package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrailerTest {
    @Test
    fun `transforma codigo do YouTube em link`() {
        assertEquals("https://www.youtube.com/watch?v=BIhNsAtPbPI", Trailer.url("BIhNsAtPbPI"))
    }

    @Test
    fun `mantem link completo e ignora valor vazio ou estranho`() {
        assertEquals("https://youtu.be/abc", Trailer.url("https://youtu.be/abc"))
        assertNull(Trailer.url(""))
        assertNull(Trailer.url("sem trailer"))
    }
}
