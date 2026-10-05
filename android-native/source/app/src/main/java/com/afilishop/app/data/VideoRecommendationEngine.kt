package com.afilishop.app.data

import android.content.Context
import com.afilishop.app.model.SocialVideo
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

/**
 * Ordena somente o feed "Para você" usando sinais leves mantidos por conta.
 *
 * A ideia aqui é evitar um feed repetitivo: interesse explícito pesa mais,
 * vídeos já vistos perdem força, conteúdo recente ganha um pequeno impulso e
 * o resultado final tenta não colocar o mesmo criador em sequência quando há
 * alternativa disponível.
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
        val editor = preferences.edit()
        val watched = watchedCount(video.id)
        editor.putInt(videoWatchKey(video.id), (watched + 1).coerceAtMost(100))
        editor.putLong(videoSeenAtKey(video.id), System.currentTimeMillis())
        video.userId?.takeIf { it.isNotBlank() }?.let {
            editor.putString(lastCreatorKey(), it)
        }
        editor.apply()
    }

    fun recordLike(video: SocialVideo) {
        addSignals(video, multiplier = 2.5f)
        preferences.edit().putBoolean(videoLikedKey(video.id), true).apply()
    }

    /**
     * Métodos preparados para os próximos sinais do player. Eles já usam a
     * mesma escala de interesse do feed e podem ser chamados sem alterar o
     * algoritmo novamente quando salvar/compartilhar/comentar forem ligados.
     */
    fun recordSave(video: SocialVideo) = addSignals(video, multiplier = 3.0f)
    fun recordShare(video: SocialVideo) = addSignals(video, multiplier = 3.4f)
    fun recordComment(video: SocialVideo) = addSignals(video, multiplier = 2.8f)
    fun recordProductOpen(video: SocialVideo) = addSignals(video, multiplier = 2.2f)

    fun recordReplay(video: SocialVideo) {
        val now = System.currentTimeMillis()
        val lastReplaySignal = preferences.getLong(videoReplaySignalAtKey(video.id), 0L)
        if (lastReplaySignal > 0L && now - lastReplaySignal < REPLAY_SIGNAL_COOLDOWN_MS) return
        addSignals(video, multiplier = 2.0f)
        preferences.edit().putLong(videoReplaySignalAtKey(video.id), now).apply()
    }

    fun recordSkip(video: SocialVideo) {
        addSignals(video, multiplier = -0.45f)
        preferences.edit()
            .putLong(videoSeenAtKey(video.id), System.currentTimeMillis())
            .apply()
    }

    fun rank(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.size < 2) return videos

        val sponsoredByPosition = videos.mapIndexedNotNull { index, video ->
            video.takeIf { !it.promotionCampaignId.isNullOrBlank() }?.let { index to it }
        }.toMap()
        if (sponsoredByPosition.isEmpty()) return rankOrganic(videos)

        val rankedOrganic = rankOrganic(
            videos.filter { it.promotionCampaignId.isNullOrBlank() },
        ).iterator()
        return List(videos.size) { index ->
            sponsoredByPosition[index] ?: rankedOrganic.next()
        }
    }

    private fun rankOrganic(videos: List<SocialVideo>): List<SocialVideo> {
        if (videos.size < 2) return videos

        val lastCreator = preferences.getString(lastCreatorKey(), null)
        val scored = videos.mapIndexed { index, video ->
            val interest = topics(video)
                .sumOf { signalScore(it).toDouble() }
                .toFloat()
            val engagement = engagementQuality(video)
            val freshness = freshnessBonus(video.createdAt)
            val seenPenalty = seenPenalty(video.id)
            val likedBonus = if (preferences.getBoolean(videoLikedKey(video.id), false)) 2.2f else 0f
            val creatorRepeatPenalty = if (!lastCreator.isNullOrBlank() && video.userId == lastCreator) 2.0f else 0f
            val featuredBonus = if (video.isFeatured == true) 0.45f else 0f

            RankedVideo(
                originalIndex = index,
                video = video,
                score = interest + engagement + freshness + likedBonus + featuredBonus - seenPenalty - creatorRepeatPenalty,
            )
        }

        val ordered = scored
            .sortedWith(
                compareByDescending<RankedVideo> { it.score }
                    .thenBy { it.originalIndex },
            )

        return diversifyCreators(ordered).map(RankedVideo::video)
    }

    private fun diversifyCreators(input: List<RankedVideo>): List<RankedVideo> {
        if (input.size < 3) return input

        val remaining = input.toMutableList()
        val result = ArrayList<RankedVideo>(input.size)
        var previousCreator: String? = null
        var previousTheme: String? = null

        while (remaining.isNotEmpty()) {
            val diverseIndex = remaining.indexOfFirst { candidate ->
                val creator = candidate.video.userId
                val theme = primaryTheme(candidate.video)
                (creator.isNullOrBlank() || creator != previousCreator) &&
                    (theme == null || theme != previousTheme)
            }
            val creatorDiverseIndex = remaining.indexOfFirst { candidate ->
                val creator = candidate.video.userId
                creator.isNullOrBlank() || creator != previousCreator
            }
            val index = when {
                diverseIndex >= 0 -> diverseIndex
                creatorDiverseIndex >= 0 -> creatorDiverseIndex
                else -> 0
            }
            val chosen = remaining.removeAt(index)
            result += chosen
            previousCreator = chosen.video.userId?.takeIf { it.isNotBlank() }
            previousTheme = primaryTheme(chosen.video)
        }
        return result
    }

    private fun primaryTheme(video: SocialVideo): String? =
        topics(video).firstOrNull { it.startsWith("theme:") }

    private fun addSignals(video: SocialVideo, multiplier: Float) {
        val editor = preferences.edit()
        topics(video).forEach { topic ->
            val weight = when {
                topic.startsWith("category:") -> 6f
                topic.startsWith("theme:") -> 4f
                else -> 1f
            } * multiplier
            val current = signalScore(topic)
            val next = (current * 0.985f + weight).coerceIn(-45f, 120f)
            editor.putFloat(preferenceKey(topic), next)
            editor.putLong(signalUpdatedAtKey(topic), System.currentTimeMillis())
        }
        editor.apply()
    }

    private fun engagementQuality(video: SocialVideo): Float {
        val views = video.viewsCount.coerceAtLeast(0)
        val likes = (video.likesCount ?: 0).coerceAtLeast(0)
        val comments = (video.commentsCount ?: 0).coerceAtLeast(0)
        val shares = video.sharesCount.coerceAtLeast(0)
        val saves = (video.savesCount ?: 0).coerceAtLeast(0)

        // Popularidade entra só como desempate leve. Interação por visualização
        // vale mais do que volume bruto para não favorecer apenas contas grandes.
        val interactions = likes + comments * 2.0 + shares * 2.4 + saves * 2.2
        val rate = if (views > 0) (interactions / views.toDouble()).coerceAtMost(1.5) else 0.0
        val volume = ln(1.0 + views.toDouble()).coerceAtMost(12.0)
        return (rate * 7.0 + volume * 0.18).toFloat()
    }

    private fun freshnessBonus(createdAt: String?): Float {
        val instant = createdAt
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: return 0f
        val ageHours = Duration.between(instant, Instant.now())
            .toHours()
            .coerceAtLeast(0)
        return when {
            ageHours <= 6 -> 2.2f
            ageHours <= 24 -> 1.5f
            ageHours <= 72 -> 0.9f
            ageHours <= 168 -> 0.35f
            else -> 0f
        }
    }

    private fun seenPenalty(videoId: String): Float {
        val count = watchedCount(videoId)
        if (count <= 0) return -1.2f // pequeno bônus de descoberta para vídeo ainda não visto

        val seenAt = preferences.getLong(videoSeenAtKey(videoId), 0L)
        val hoursSinceSeen = if (seenAt > 0L) {
            ((System.currentTimeMillis() - seenAt).coerceAtLeast(0L) / 3_600_000L)
        } else Long.MAX_VALUE

        val repetition = when {
            count >= 5 -> 8.0f
            count >= 3 -> 5.0f
            count == 2 -> 3.4f
            else -> 2.0f
        }
        val recency = when {
            hoursSinceSeen < 1 -> 4.0f
            hoursSinceSeen < 6 -> 2.5f
            hoursSinceSeen < 24 -> 1.4f
            else -> 0f
        }
        return repetition + recency
    }

    private fun topics(video: SocialVideo): Set<String> {
        val result = linkedSetOf<String>()
        video.categoryId?.takeIf { it.isNotBlank() }?.let { result += "category:$it" }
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

    private fun watchedCount(videoId: String): Int = preferences.getInt(videoWatchKey(videoId), 0)

    private fun signalScore(topic: String): Float {
        val raw = preferences.getFloat(preferenceKey(topic), 0f)
        if (raw == 0f) return 0f

        val updatedAt = preferences.getLong(signalUpdatedAtKey(topic), 0L)
        if (updatedAt <= 0L) return raw

        val ageMillis = (System.currentTimeMillis() - updatedAt).coerceAtLeast(0L)
        val ageDays = ageMillis / 86_400_000.0
        val decay = 0.5.pow(ageDays / 30.0).toFloat().coerceAtLeast(0.18f)
        return raw * decay
    }

    private fun preferenceKey(topic: String): String = "$viewerKey:$topic"
    private fun signalUpdatedAtKey(topic: String): String = "$viewerKey:$topic:updated_at"
    private fun videoWatchKey(videoId: String): String = "$viewerKey:video:$videoId:watches"
    private fun videoSeenAtKey(videoId: String): String = "$viewerKey:video:$videoId:last_seen"
    private fun videoLikedKey(videoId: String): String = "$viewerKey:video:$videoId:liked"
    private fun videoReplaySignalAtKey(videoId: String): String = "$viewerKey:video:$videoId:replay_signal_at"
    private fun lastCreatorKey(): String = "$viewerKey:last_creator"

    private fun normalize(value: String): String = Normalizer
        .normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")

    private data class RankedVideo(
        val originalIndex: Int,
        val video: SocialVideo,
        val score: Float,
    )

    private companion object {
        const val REPLAY_SIGNAL_COOLDOWN_MS = 10 * 60_000L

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
