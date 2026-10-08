package com.afilishop.app.model

import java.text.Normalizer
import java.util.Locale

/** Product taxonomy takes precedence; social posts may remain uncategorized. */
fun resolvePublicationCategory(
    description: String,
    categories: List<Category>,
    productCategoryId: String? = null,
    selectedCategoryId: String? = null,
    hasProduct: Boolean = false,
): String? {
    if (hasProduct) {
        productCategoryId?.takeIf { it.isNotBlank() }?.let { return it }
        selectedCategoryId?.takeIf { it.isNotBlank() }?.let { return it }
        // Hashtags describe the post, not necessarily the product being sold.
        return null
    }
    val words = contentWords(description)
    if (words.isEmpty()) return null
    val phrase = " ${words.joinToString(" ")} "
    val descriptiveWords = descriptionKeywordSignals(description).toSet()
    val topics = descriptionTopicSignals(description)
    val matches = categories.filter { category ->
        category.id.isNotBlank() && listOfNotNull(category.name, category.slug)
            .any { label ->
                val labelWords = contentWords(label)
                labelWords.isNotEmpty() && (
                    " ${labelWords.joinToString(" ")} " in phrase ||
                    labelWords.joinToString("") in words ||
                    descriptionKeywordSignals(label).let { terms ->
                        terms.isNotEmpty() && terms.all { it in descriptiveWords }
                    } ||
                    descriptionTopicSignals(label).any { it in topics }
                )
            }
    }.map { it.id }.distinct()
    // Mixed subjects remain useful signals without forcing one category.
    return matches.singleOrNull()
}

private fun contentWords(value: String): List<String> = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")
    .lowercase(Locale.ROOT)
    .split(Regex("[^\\p{L}\\p{N}]+"))
    .filter { it.isNotBlank() }

/** Lexical topic hints, not claims that we understood the video itself. */
fun descriptionTopicSignals(value: String): Set<String> {
    val words = contentWords(value).toSet()
    return TOPIC_WORDS.filterValues { aliases -> aliases.any { it in words } }.keys
}

/** Open vocabulary: every descriptive word can become a learned interest. */
fun descriptionKeywordSignals(value: String, max: Int = 64): List<String> = contentWords(value)
    .asSequence()
    .filter(::descriptiveWord)
    .map(::canonicalContentWord)
    .distinct().take(max.coerceAtLeast(0)).toList()

/** Adjacent words retain context, such as “banco de jardim”. */
fun descriptionPhraseSignals(value: String): List<String> = contentWords(value)
    .filter(::descriptiveWord)
    .map(::canonicalContentWord)
    .zipWithNext { first, second -> "$first:$second" }
    .distinct().take(24)

private fun descriptiveWord(word: String): Boolean =
    (word.length >= 3 || word in SHORT_CONTENT_WORDS) && word !in CONTENT_STOP_WORDS

/** Conservative lexical normalization; unknown subjects remain open vocabulary. */
private fun canonicalContentWord(word: String): String {
    if (word.length < 5 || word in UNINFLECTED_WORDS || word.endsWith("us")) return word
    return when {
        word.endsWith("oes") || word.endsWith("aes") -> word.dropLast(3) + "ao"
        word.endsWith("ais") -> word.dropLast(2) + "l"
        word.endsWith("eis") -> word.dropLast(3) + "el"
        word.endsWith("res") -> word.dropLast(2)
        word.endsWith("ns") -> word.dropLast(2) + "m"
        word.endsWith("s") && !word.endsWith("is") -> word.dropLast(1)
        else -> word
    }
}

private val SHORT_CONTENT_WORDS = setOf("ia", "ai", "pc", "vr", "3d", "2d", "dj", "ti", "ux", "ui", "tv")
private val UNINFLECTED_WORDS = setOf(
    "atlas", "lapis", "onibus", "virus", "tenis", "oculos", "ferias", "parabens",
    "ingles", "portugues", "frances", "chines", "japones",
)

private val CONTENT_STOP_WORDS = setOf(
    "para", "com", "uma", "umas", "uns", "esse", "essa", "este", "esta", "mais", "muito",
    "video", "videos", "produto", "produtos", "oferta", "aqui", "voce", "sobre", "que", "por",
    "dos", "das", "de", "do", "da", "em", "no", "na", "e", "o", "a", "os", "as",
    "meu", "minha", "meus", "minhas", "seu", "sua", "seus", "suas", "hoje", "agora",
    "novo", "nova", "novos", "novas", "todo", "toda", "todos", "todas", "bom", "boa",
    "isso", "isto", "nesse", "nessa", "neste", "nesta", "tambem", "entao", "apenas",
)

private val TOPIC_WORDS = mapOf(
    "danca" to setOf("danca", "dancas", "dancinha", "dancinhas", "dancando", "dancar", "coreografia", "coreografias"),
    "culinaria" to setOf("culinaria", "cozinha", "cozinhar", "cozinhando", "receita", "receitas"),
    "fitness" to setOf("fitness", "academia", "treino", "treinos", "musculacao"),
    "beleza" to setOf("beleza", "maquiagem", "maquiagens", "skincare", "cosmetico", "cosmeticos"),
    "games" to setOf("game", "games", "gamer", "jogo", "jogos", "gameplay"),
    "pets" to setOf("pet", "pets", "cachorro", "cachorros", "gato", "gatos"),
)

fun publicationCategoryRequired(productId: String?, productExternalUrl: String?): Boolean =
    !productId.isNullOrBlank() || !productExternalUrl.isNullOrBlank()
