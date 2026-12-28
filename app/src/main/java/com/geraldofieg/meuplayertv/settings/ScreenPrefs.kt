package com.geraldofieg.meuplayertv.settings

import android.content.Context

/** Formas de mostrar o vídeo. [ratio] só vale para as opções que forçam uma proporção. */
enum class AspectOption(val label: String, val ratio: Float?, val shortLabel: String) {
    AUTO("Automático (16:9 sem deformar)", null, "Automático"),
    R16_9("Forçar 16:9", 16f / 9f, "16:9"),
    R4_3("Forçar 4:3", 4f / 3f, "4:3"),
    R21_9("Forçar 21:9 (cinema)", 21f / 9f, "21:9"),
    CROP("Preencher a tela (corta as bordas)", null, "Preencher"),
    STRETCH("Esticar até as bordas (deforma)", null, "Esticar"),
}

/**
 * Opções que mudam de fato a imagem de um vídeo [video] numa tela [screen] (largura ÷ altura).
 * Das que dão o mesmo resultado fica só a primeira. Sem o tamanho do vídeo, ficam todas.
 */
fun visibleAspects(video: Float, screen: Float): List<AspectOption> =
    if (video <= 0f || screen <= 0f) AspectOption.entries.toList()
    else AspectOption.entries.distinctBy { aspectResult(it, video, screen) }

/** A próxima opção, a partir de [current], que muda a imagem. */
fun nextAspect(current: AspectOption, video: Float, screen: Float): AspectOption {
    val list = visibleAspects(video, screen)
    val here = if (video <= 0f || screen <= 0f) list.indexOf(current)
    else list.indexOfFirst { aspectResult(it, video, screen) == aspectResult(current, video, screen) }
    return list[(here + 1) % list.size]
}

private fun aspectResult(option: AspectOption, video: Float, screen: Float): String {
    fun same(a: Float, b: Float) = kotlin.math.abs(a - b) < 0.02f
    return when (option) {
        AspectOption.STRETCH -> "cheia"
        AspectOption.CROP -> if (same(video, screen)) "cheia" else "cortada"
        else -> {
            val ratio = option.ratio ?: video
            if (same(ratio, screen)) "cheia" else Math.round(ratio * 50).toString()
        }
    }
}

enum class SubtitleEdge { NONE, OUTLINE, SHADOW }

/** Estilos de legenda. As cores são ARGB. */
enum class SubtitlePreset(
    val label: String,
    val textColor: Int,
    val backgroundColor: Int,
    val edge: SubtitleEdge,
    val edgeColor: Int,
) {
    WHITE_OUTLINE("Branca com contorno preto", 0xFFFFFFFF.toInt(), 0x00000000, SubtitleEdge.OUTLINE, 0xFF000000.toInt()),
    WHITE_SHADOW("Branca com sombra", 0xFFFFFFFF.toInt(), 0x00000000, SubtitleEdge.SHADOW, 0xFF000000.toInt()),
    WHITE_ON_BLACK("Branca sobre faixa preta", 0xFFFFFFFF.toInt(), 0xCC000000.toInt(), SubtitleEdge.NONE, 0xFF000000.toInt()),
    YELLOW_OUTLINE("Amarela com contorno preto", 0xFFFFEB3B.toInt(), 0x00000000, SubtitleEdge.OUTLINE, 0xFF000000.toInt()),
    BLACK_OUTLINE("Preta com contorno branco (cenas claras)", 0xFF000000.toInt(), 0x00000000, SubtitleEdge.OUTLINE, 0xFFFFFFFF.toInt()),
    BLACK_ON_WHITE("Preta sobre faixa clara", 0xFF000000.toInt(), 0xDDFFFFFF.toInt(), SubtitleEdge.NONE, 0xFFFFFFFF.toInt()),
}

/** Tamanhos da legenda como fração da altura da tela. */
val SUBTITLE_SIZES = listOf("Pequena" to 0.04f, "Média" to 0.0533f, "Grande" to 0.07f, "Muito grande" to 0.09f)

/** Ajustes de tela e de legenda, guardados no aparelho. */
class ScreenPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("screen", Context.MODE_PRIVATE)

    /** Margem de segurança, em % da tela, para o que a TV corta nas bordas. */
    var safeMargin: Int
        get() = prefs.getInt("safe_margin", DEFAULT_MARGIN).coerceIn(0, MAX_MARGIN)
        set(value) = prefs.edit().putInt("safe_margin", value.coerceIn(0, MAX_MARGIN)).apply()

    /** Em filme e série a proporção é guardada por título (começa no Automático). */
    private val aspectKey: String get() = titleKey?.let { "aspect_$it" } ?: "aspect"

    var aspectIndex: Int
        get() = prefs.getInt(aspectKey, 0).coerceIn(0, AspectOption.entries.lastIndex)
        set(value) = prefs.edit().putInt(aspectKey, Math.floorMod(value, AspectOption.entries.size)).apply()

    /** Tamanho da imagem, em % da área disponível. */
    var sizePercent: Int
        get() = prefs.getInt("size", 100).coerceIn(MIN_SIZE, 100)
        set(value) = prefs.edit().putInt("size", value.coerceIn(MIN_SIZE, 100)).apply()

    var subtitleStyleIndex: Int
        get() = prefs.getInt("sub_style", 0).coerceIn(0, SubtitlePreset.entries.lastIndex)
        set(value) = prefs.edit().putInt("sub_style", Math.floorMod(value, SubtitlePreset.entries.size)).apply()

    var subtitleSizeIndex: Int
        get() = prefs.getInt("sub_size", 1).coerceIn(0, SUBTITLE_SIZES.lastIndex)
        set(value) = prefs.edit().putInt("sub_size", value.coerceIn(0, SUBTITLE_SIZES.lastIndex)).apply()

    val aspect: AspectOption get() = AspectOption.entries[aspectIndex]

    fun cycleAspect() {
        aspectIndex = nextAspect(aspect, videoRatio, screenRatio).ordinal
    }
    val subtitleStyle: SubtitlePreset get() = SubtitlePreset.entries[subtitleStyleIndex]

    /** Volta ao padrão, sem apagar a proporção guardada dos outros títulos. */
    fun reset() {
        val edit = prefs.edit()
        prefs.all.keys.filter { !it.startsWith("aspect_") || it == aspectKey }.forEach { edit.remove(it) }
        edit.apply()
    }

    companion object {
        /** Filme ou série aberto no player; nulo fora dele e nos canais ao vivo. */
        var titleKey: String? = null
        /** Formato do vídeo aberto e da área do player (largura ÷ altura); zero quando não se sabe. */
        var videoRatio = 0f
        var screenRatio = 0f
        const val DEFAULT_MARGIN = 4
        const val MAX_MARGIN = 10
        const val MIN_SIZE = 50
    }
}
