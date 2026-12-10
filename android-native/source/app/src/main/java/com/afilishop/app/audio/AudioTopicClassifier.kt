package com.afilishop.app.audio

import java.text.Normalizer
import java.util.Locale

/**
 * Experimental, offline-only topic extraction from speech. NOT a safety or age classifier.
 * Multi-label and conservative: unknown speech never produces a fabricated category.
 */
object AudioTopicClassifier {
    data class Topic(val category: String, val subtopic: String, val matchedTerms: List<String>)
    data class Result(val transcript: String, val topics: List<Topic>) {
        val isUncertain: Boolean get() = topics.isEmpty()
    }

    private val vocabulary: Map<Pair<String, String>, Set<String>> = linkedMapOf(
        ("Esportes" to "Futebol") to setOf("futebol", "jogo de futebol", "gol", "copa do mundo"),
        ("Esportes" to "Voleibol") to setOf("volei", "voleibol", "levantador", "saque de volei"),
        ("Esportes" to "Basquete") to setOf("basquete", "nba", "cesta de tres"),
        ("Tecnologia" to "Robótica") to setOf("robotica", "robo", "robos", "arduino", "automacao"),
        ("Tecnologia" to "Programação") to setOf("programacao", "codigo fonte", "desenvolvimento de software"),
        ("Educação" to "Matemática") to setOf("matematica", "multiplicacao", "divisao", "equacao"),
        ("Educação" to "Livros e leitura") to setOf("livro", "livros", "leitura", "biblioteca", "literatura"),
        ("Educação" to "Estudo") to setOf("estudo", "estudar", "aula", "aprender", "ensinar"),
        ("Culinária" to "Receitas") to setOf("receita", "cozinhar", "ingredientes", "bolo", "culinaria"),
        ("Natureza" to "Animais") to setOf("animais", "cachorro", "gato", "passaro", "veterinario"),
        ("Jogos" to "Games") to setOf("gameplay", "videogame", "jogo eletronico", "minecraft"),
        ("Música" to "Música") to setOf("musica", "violao", "guitarra", "cantar", "cantando"),
    )

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("[\\p{M}]"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun classify(transcript: String): Result {
        val normalized = " ${normalize(transcript)} "
        if (normalized.trim().isEmpty()) return Result(transcript, emptyList())
        val matched = vocabulary.mapNotNull { (key, words) ->
            val hits = words.filter { " ${normalize(it)} " in normalized }
            if (hits.isEmpty()) null else Topic(key.first, key.second, hits.sorted())
        }
        return Result(transcript, matched)
    }
}
