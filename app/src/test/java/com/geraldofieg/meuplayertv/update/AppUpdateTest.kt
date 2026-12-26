package com.geraldofieg.meuplayertv.update

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateTest {
    @Test
    fun `le o arquivo de versao publicado`() {
        val v = AppUpdate.parse("""{"versionCode":42,"versionName":"0.1.42","apk":"https://exemplo/app.apk"}""")
        assertEquals(42, v.code)
        assertEquals("0.1.42", v.name)
        assertEquals("https://exemplo/app.apk", v.apkUrl)
    }

    @Test
    fun `usa o endereco fixo quando o arquivo nao traz o apk`() {
        val v = AppUpdate.parse("""{"versionCode":7}""")
        assertEquals("7", v.name)
        assertEquals(AppUpdate.APK_URL, v.apkUrl)
    }
}
