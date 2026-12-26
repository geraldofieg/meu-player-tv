package com.geraldofieg.meuplayertv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WhatsNewTest {
    @Test
    fun `troca Nova versao pelo numero instalado e separa as secoes`() {
        val list = WhatsNew.parse("## Nova versão\n- a\n- b\n\n## Versão 0.1.1 • 01/01\n- c\n", "0.1.9")
        assertEquals(2, list.size)
        assertEquals("Versão 0.1.9 (instalada)", list[0].title)
        assertEquals(listOf("a", "b"), list[0].items)
        assertEquals(listOf("c"), list[1].items)
    }

    @Test
    fun `arquivo do app comeca pela versao nova e nenhuma secao fica vazia`() {
        val file = listOf("src/main/assets/novidades.md", "app/src/main/assets/novidades.md").map(::File).first { it.exists() }
        val list = WhatsNew.parse(file.readText(), "x")
        assertEquals("Versão x (instalada)", list.first().title)
        list.forEach { assertTrue("seção sem itens: ${it.title}", it.items.isNotEmpty()) }
    }

    @Test
    fun `junta tudo o que a pessoa ainda nao viu`() {
        val list = WhatsNew.parse("## Nova versão\n- a\n\n## Versão 0.1.8 • 01/01\n- b\n\n## Versão 0.1.5 • 01/01\n- c\n", "0.1.9")
        assertEquals(3, WhatsNew.unseen(list, 4).size)
        assertEquals(2, WhatsNew.unseen(list, 5).size)
        assertEquals(1, WhatsNew.unseen(list, 8).size)
        assertEquals(1, WhatsNew.unseen(list, -1).size)
    }
}
