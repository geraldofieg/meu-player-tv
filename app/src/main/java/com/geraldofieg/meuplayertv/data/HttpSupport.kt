package com.geraldofieg.meuplayertv.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Alguns servidores respondem com uma página HTML que redireciona por JavaScript
 * (window.location) ou por meta refresh, em vez de devolver o conteúdo direto.
 * O OkHttp não segue esse tipo de redirecionamento, então fazemos isso aqui,
 * por poucos saltos, para o caso de ser uma página intermediária legítima.
 */
private val jsRedirect =
    Regex("""(?:window\.)?location(?:\.href)?\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val jsReplace =
    Regex("""location\.replace\(\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val metaRefresh =
    Regex("""http-equiv=["']?refresh["']?[^>]*url=([^"'>\s]+)""", RegexOption.IGNORE_CASE)

fun OkHttpClient.getFollowingJsRedirects(
    url: String,
    userAgent: String,
    maxHops: Int = 3,
): String {
    var current = url
    var lastBody = ""
    repeat(maxHops + 1) {
        val request = Request.Builder()
            .url(current)
            .header("User-Agent", userAgent)
            .build()
        newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("O servidor respondeu com HTTP ${response.code}.")
            lastBody = response.body?.string() ?: error("O servidor devolveu uma resposta vazia.")
            if (!lastBody.trimStart().startsWith("<")) return lastBody
            val target = jsRedirect.find(lastBody)?.groupValues?.get(1)
                ?: jsReplace.find(lastBody)?.groupValues?.get(1)
                ?: metaRefresh.find(lastBody)?.groupValues?.get(1)
                ?: return lastBody
            val base = current.toHttpUrlOrNull() ?: return lastBody
            current = base.resolve(target)?.toString() ?: return lastBody
        }
    }
    return lastBody
}

/** Esconde usuário e senha ao mostrar a resposta crua do servidor em mensagens de erro. */
fun String.maskCredentials(): String = this
    .replace(Regex("""(?i)(password=)[^&"'\s]+"""), "$1***")
    .replace(Regex("""(?i)(username=)[^&"'\s]+"""), "$1***")
