package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.settings.AspectOption.AUTO
import com.geraldofieg.meuplayertv.settings.AspectOption.CROP
import com.geraldofieg.meuplayertv.settings.AspectOption.R16_9
import com.geraldofieg.meuplayertv.settings.AspectOption.R21_9
import com.geraldofieg.meuplayertv.settings.AspectOption.R4_3
import com.geraldofieg.meuplayertv.settings.nextAspect
import com.geraldofieg.meuplayertv.settings.visibleAspects
import org.junit.Assert.assertEquals
import org.junit.Test

class AspectCycleTest {
    private val tv = 16f / 9f

    @Test
    fun `video 16 por 9 fica so com o que muda a imagem`() {
        assertEquals(listOf(AUTO, R4_3, R21_9), visibleAspects(1280f / 720f, tv))
        assertEquals(R4_3, nextAspect(R16_9, tv, tv))
        assertEquals(AUTO, nextAspect(R21_9, tv, tv))
    }

    @Test
    fun `video 4 por 3 oferece 16 por 9 e cortar`() {
        assertEquals(listOf(AUTO, R16_9, R21_9, CROP), visibleAspects(4f / 3f, tv))
    }
}
