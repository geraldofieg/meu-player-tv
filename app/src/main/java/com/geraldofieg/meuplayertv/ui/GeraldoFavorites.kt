package com.geraldofieg.meuplayertv.ui

import java.text.Normalizer

/**
 * Canais favoritos do Geraldo na versão antiga, copiados das fotos da tela (Ao vivo → Favoritos).
 * Só entram quando ele aperta "Restaurar favoritos do Geraldo" no menu da engrenagem.
 */
object GeraldoFavorites {
    const val DONE_KEY = "geraldo_restored"

    val NAMES = listOf(
        "GLOBO TV ANHANGUERA PALMAS HD+",
        "SBT SP HD+",
        "BAND SP HD+",
        "TV CULTURA HD+",
        "TV DIARIO FORTALEZA HD+",
        "SPORTV HD+",
        "SPORTV 2 HD+",
        "SPORTV 3 HD+",
        "FISH TV HD+",
        "ESPN HD+",
        "ESPN 2 HD+",
        "ESPN 3 HD+",
        "ESPN 4 HD+",
        "ESPN 5 HD+",
        "ESPN 6 HD+",
        "ANIMAL PLANET HD+",
        "HISTORY CHANNEL HD+",
        "H2 HD+",
        "ARTE 1 HD+",
        "CURTA! HD+",
        "FOOD NETWORK HD+",
        "GNT HD+",
        "MODO VIAGEM HD+",
        "MULTISHOW HD+",
        "GLOBO NEWS HD+",
    )

    /** Recebe (id, nome) dos canais e devolve os ids achados e os nomes que não apareceram. Um canal por nome. */
    fun match(channels: List<Pair<String, String>>): Pair<List<String>, List<String>> {
        val byName = LinkedHashMap<String, String>()
        channels.forEach { (id, name) -> byName.putIfAbsent(key(name), id) }
        val ids = mutableListOf<String>()
        val missing = mutableListOf<String>()
        NAMES.forEach { name ->
            val id = byName[key(name)]
            if (id != null) ids += id else missing += name
        }
        return ids to missing
    }

    /** Ignora maiúsculas, acentos e espaços repetidos. */
    fun key(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .uppercase()
}
