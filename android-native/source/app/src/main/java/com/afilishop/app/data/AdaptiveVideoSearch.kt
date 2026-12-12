package com.afilishop.app.data

import com.afilishop.app.model.SocialVideo
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Local, bounded search memory. No raw keystrokes, network or AI requests. */
internal data class SearchChoice(
    val query: String,
    val atMs: Long,
    val videoId: String? = null,
    val creatorId: String? = null,
)

private val combiningMarks = Regex("\\p{M}+")
private val tokenSeparators = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizedSearchText(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace(tokenSeparators, " ").trim()

private const val SEARCH_MEMORY_AGE = 30L * 24 * 60 * 60 * 1000

internal fun pruneSearchChoices(choices: List<SearchChoice>, now: Long): List<SearchChoice> =
    choices.filter { it.atMs in (now - SEARCH_MEMORY_AGE)..now && it.query.isNotBlank() }
        .sortedByDescending { it.atMs }.take(60)

internal fun decodeSearchChoices(raw: String?): List<SearchChoice> = runCatching {
    val array = JSONArray(raw ?: "[]")
    (0 until minOf(array.length(), 60)).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        val q = normalizedSearchText(item.optString("q").take(120))
        if (q.length < 2) null else SearchChoice(q, item.optLong("t"),
            item.optString("v").takeIf { it.isNotBlank() },
            item.optString("c").takeIf { it.isNotBlank() })
    }
}.getOrDefault(emptyList())

internal fun encodeSearchChoices(choices: List<SearchChoice>): String =
    JSONArray().apply {
        choices.take(60).forEach { choice ->
            put(JSONObject().put("q", choice.query).put("t", choice.atMs)
                .put("v", choice.videoId.orEmpty()).put("c", choice.creatorId.orEmpty()))
        }
    }.toString()

/** Retain the existing history, order matching suggestions by recent actual use. */
internal fun adaptiveSearchSuggestions(history: List<String>, choices: List<SearchChoice>, prefix: String): List<String> {
    val q = normalizedSearchText(prefix)
    val counts = choices.filter { it.videoId == null && it.creatorId == null }.groupingBy { it.query }.eachCount()
    return history.filter { q.isEmpty() || normalizedSearchText(it).contains(q) }
        .sortedByDescending { minOf(counts[normalizedSearchText(it)] ?: 0, 5) }.take(20)
}

/** Current query determines relevance. Past choices can only break ties within
 * a matching tier; cannot add a result or override safety/visibility filtering.
 */
internal fun adaptiveSearchOrder(result: VideoTopicSearchResult, query: String, choices: List<SearchChoice>): VideoTopicSearchResult {
    val q = normalizedSearchText(query)
    val words = videoTopicTerms(q)
    if (words.isEmpty() || choices.isEmpty()) return result
    val past = choices.filter { it.query == q }.take(12)
    if (past.isEmpty()) return result
    val creatorNames = result.creators.associate { it.id to it.displayName.orEmpty() }
    fun relevance(v: SocialVideo): Int {
        val name = normalizedSearchText(v.profile?.displayName ?: v.userId?.let(creatorNames::get).orEmpty())
        val fields = normalizedSearchText(listOf(v.caption.orEmpty(), v.productTitle.orEmpty(), v.aiTopics.joinToString(" "), name).joinToString(" "))
        val tokens = fields.split(" ")
        return if (words.all { w -> tokens.any { it.startsWith(w) } }) 2
            else if (words.any { w -> tokens.any { it.startsWith(w) } }) 1 else 0
    }
    fun preference(v: SocialVideo): Int = minOf(3, past.count { it.videoId == v.id }) * 2 +
        minOf(2, past.count { it.creatorId != null && it.creatorId == v.userId })
    // Unmatched/semantic-only rows retain their original relative order.
    val scores = result.videos.associate { video ->
        val tier = relevance(video)
        video.id to (tier to if (tier > 0) preference(video) else 0)
    }
    val videos = result.videos.sortedWith(compareByDescending<SocialVideo> { scores.getValue(it.id).first }
        .thenByDescending { scores.getValue(it.id).second })
    return result.copy(videos = videos)
}
