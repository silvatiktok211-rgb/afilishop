package com.afilishop.app

import com.afilishop.app.util.VipAssistantConversation as Conversation
import org.junit.Assert.*
import org.junit.Test

class VipAssistantConversationTest {
    @Test fun extractsSharedTextWithoutChangingAffiliateParameters() {
        val url = "https://www.mercadolivre.com.br/p/MLB123456?matt_tool=123&ref=a%2Fb#origin=share"
        assertEquals(url, Conversation.sharedLink("Olha este produto!\n$url"))
        assertEquals("https://meli.la/AbC123", Conversation.sharedLink("Confira: (https://meli.la/AbC123)."))
    }

    @Test fun doesNotRecognizeStoreNamesInsideAnotherHostOrQuery() {
        for (url in listOf("https://mercadolivre.com.br.example.org/item", "https://example.org/?next=mercadolivre.com.br", "https://mercadolivre.com.br@example.org/item", "https://example.org@mercadolivre.com.br/item")) {
            assertNull(url, Conversation.sharedLink(url))
        }
        assertNull(Conversation.sharedLink("fone bluetooth"))
    }

    @Test fun emptyLinkResultOffersNameSearchInsteadOfAssertingAnInactiveListing() {
        val reply = Conversation.searchResult(0, true)
        assertTrue(reply.contains("não consegui carregar"))
        assertTrue(reply.contains("marca ou o modelo"))
        assertFalse(reply.contains("anúncio ativo"))
        assertFalse(reply.contains("Copie novamente"))
    }

    @Test fun resultsNeverPromiseExactMatchOrConfirmedPrice() {
        for (count in listOf(1, 3)) for (link in listOf(true, false)) {
            val reply = Conversation.searchResult(count, link)
            assertFalse(reply.contains("preço confirmado"))
            assertFalse(reply.contains("anúncio exato"))
            assertFalse(reply.contains("Consegui abrir"))
        }
    }

    @Test fun followUpAfterFailedLinkRemainsConversational() {
        assertTrue(Conversation.reply("Não deu certo!", null, 12, true)!!.contains("pelo nome"))
        assertTrue(Conversation.reply("E agora?", null, 12, true)!!.contains("não consegui carregar"))
        assertFalse(Conversation.reply("E agora?", null, 12, false)!!.contains("não consegui carregar"))
        assertNull(Conversation.reply("Fone JBL Tune 510BT", null, 12, true))
    }

    @Test fun typedFailuresPreserveDifferentRecoverySteps() {
        val fallback = Conversation.searchFailure(true)
        assertTrue(Conversation.failure("daily_limit_reached", 200, fallback).contains("buscas por nome"))
        assertTrue(Conversation.failure("unauthorized", 401, fallback).contains("sessão"))
        assertTrue(Conversation.failure("product_mismatch", 200, fallback).contains("outro produto"))
        assertTrue(Conversation.failure("slot_limit_reached", 200, fallback).contains("sem espaço"))
        assertEquals(fallback, Conversation.failure("unexpected_backend_error", 500, fallback))
    }
}
