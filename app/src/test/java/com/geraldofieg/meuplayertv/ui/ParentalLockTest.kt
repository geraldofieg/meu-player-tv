package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalLockTest {
    @Test
    fun `protege os grupos de adultos e nao o resto`() {
        assertTrue(ParentalLock.isAdult("Adultos"))
        assertTrue(ParentalLock.isAdult("CANAIS | ADULTOS 24 HORAS"))
        assertFalse(ParentalLock.isAdult("Adult Swim"))
        assertFalse(ParentalLock.isAdult("Esportes"))
    }
}
