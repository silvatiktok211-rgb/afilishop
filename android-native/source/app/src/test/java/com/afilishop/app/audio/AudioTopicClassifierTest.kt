package com.afilishop.app.audio

import org.junit.Assert.*
import org.junit.Test

class AudioTopicClassifierTest {
    @Test fun roboticsInPortuguese() {
        val result = AudioTopicClassifier.classify("Hoje vou ensinar a montar um robô com Arduino")
        assertTrue(result.topics.any { it.category == "Tecnologia" && it.subtopic == "Robótica" })
    }

    @Test fun sportSynonymWithoutAccents() {
        val result = AudioTopicClassifier.classify("Um jogo de vôlei com saque incrível")
        assertTrue(result.topics.any { it.category == "Esportes" && it.subtopic == "Voleibol" })
    }

    @Test fun multipleSubjectsAndReading() {
        val result = AudioTopicClassifier.classify("Livro sobre robótica para estudar")
        assertTrue(result.topics.any { it.subtopic == "Robótica" })
        assertTrue(result.topics.any { it.subtopic == "Livros e leitura" })
    }

    @Test fun ambiguousOrSilentAudioStaysUnknown() {
        assertTrue(AudioTopicClassifier.classify("").isUncertain)
        assertTrue(AudioTopicClassifier.classify("Olá pessoal tudo bem").isUncertain)
    }

    @Test fun doesNotTreatAgeOrSafetyAsTopics() {
        val result = AudioTopicClassifier.classify("Esse vídeo é para crianças e adultos")
        assertTrue(result.topics.isEmpty())
    }
}
