package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.model.SocialVideo
import java.text.Normalizer
import java.util.Locale

/**
 * Ordena somente o feed "Para você" usando sinais leves mantidos por conta.
 * O vídeo atual nunca é movido; a tela reordena apenas os próximos itens.
 */
class VideoRecommendationEngine(
    context: Context,
    viewerId: String?,
) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "afilishop_video_interests",
        Context.MODE_PRIVATE,
    )
    private val viewerKey = viewerId?.takeIf { it.isNotBlank() } ?: "guest"

    fun recordWatch(video: SocialVideo) {
        addSignals(video, multiplier = 1f)
    }

    fun recordLike(video: SocialVideo) {
        addSignals(video, multiplier = 2.5f)
    }

    fun rank(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.size < 2) return videos
        val scored = videos.mapIndexed { index, video ->
            RankedVideo(index, video, topics(video).sumOf { signalScore(it).toDouble() }.toFloat())
        }
        if (scored.none { it.score > 0f }) return videos
        return scored
            .sortedWith(compareByDescending<RankedVideo> { it.score }.thenBy { it.originalIndex })
            .map(RankedVideo::video)
    }

    private fun addSignals(video: SocialVideo, multiplier: Float) {
        val editor = preferences.edit()
        topics(video).forEach { topic ->
            val weight = when {
                topic.startsWith("category:") -> 6f
                topic.startsWith("theme:") -> 4f
                else -> 1f
            } * multiplier
            val next = (signalScore(topic) * 0.98f + weight).coerceAtMost(120f)
            editor.putFloat(preferenceKey(topic), next)
        }
        editor.apply()
    }

    private fun topics(video: SocialVideo): Set<String> {
        val result = linkedSetOf<String>()
        video.product?.categoryId?.takeIf { it.isNotBlank() }?.let { result += "category:$it" }

        val normalizedText = normalize(
            listOfNotNull(video.caption, video.productTitle, video.product?.title).joinToString(" "),
        )
        THEME_KEYWORDS.forEach { (theme, keywords) ->
            if (keywords.any { keyword -> normalizedText.contains(keyword) }) {
                result += "theme:$theme"
            }
        }
        normalizedText
            .split(Regex("[^a-z0-9]+"))
            .asSequence()
            .filter { it.length >= 4 && it !in STOP_WORDS }
            .distinct()
            .take(6)
            .forEach { result += "word:$it" }
        return result
    }

    private fun signalScore(topic: String): Float = preferences.getFloat(preferenceKey(topic), 0f)

    private fun preferenceKey(topic: String): String = "$viewerKey:$topic"

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")

    private data class RankedVideo(
        val originalIndex: Int,
        val video: SocialVideo,
        val score: Float,
    )

    private companion object {
        val STOP_WORDS = setOf(
            "para", "com", "uma", "esse", "essa", "este", "esta", "mais", "muito",
            "video", "produto", "oferta", "afili", "shop", "aqui", "voce", "sobre",
        )

        val THEME_KEYWORDS = mapOf(
            "moda" to setOf("roupa", "moda", "camisa", "camiseta", "vestido", "calca", "tenis", "look"),
            "veiculos" to setOf("carro", "automovel", "veiculo", "moto", "motor", "pneu", "capacete"),
            "tecnologia" to setOf("celular", "smartphone", "notebook", "computador", "fone", "gamer", "eletronico"),
            "casa" to setOf("casa", "cozinha", "moveis", "decoracao", "quarto", "banheiro", "ferramenta"),
            "beleza" to setOf("beleza", "maquiagem", "perfume", "cabelo", "skincare", "cosmetico"),
            "fitness" to setOf("fitness", "academia", "treino", "esporte", "corrida", "suplemento"),
            "pets" to setOf("pet", "cachorro", "gato", "animal", "racao"),
            "comida" to setOf("comida", "receita", "cozinha", "lanche", "bebida"),
        )
    }
}
