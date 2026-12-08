package com.afilishop.app.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ConversationComposerUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun draftCanBeTypedWhileSendingIsUnavailable() {
        var draft by mutableStateOf("")
        var sends = 0
        rule.setContent {
            MaterialTheme {
                ChatComposer(content = draft, onContentChange = { draft = it },
                    canSend = false, blocked = false, canCompose = true,
                    conversationPending = true, uploading = false, recording = false,
                    onSend = { sends++ }, onAudioAction = {}, onPickMedia = {}, onCamera = {})
            }
        }
        rule.onNodeWithTag("chat-input").assertIsEnabled().performTextInput("Olá")
        rule.onNodeWithTag("chat-input").assertTextContains("Olá")
        rule.onNodeWithContentDescription("Enviar").assertIsNotEnabled()
        rule.runOnIdle { assertEquals("Olá", draft); assertEquals(0, sends) }
    }

    @Test fun requestAcceptanceEnablesSendingWithoutLosingDraft() {
        var draft by mutableStateOf("")
        var accepted by mutableStateOf(false)
        var sent = ""
        rule.setContent {
            MaterialTheme {
                ChatComposer(content = draft, onContentChange = { draft = it },
                    canSend = accepted, blocked = false, canCompose = true,
                    waitingForRequestAcceptance = !accepted,
                    uploading = false, recording = false, onSend = { sent = draft },
                    onAudioAction = {}, onPickMedia = {}, onCamera = {})
            }
        }
        rule.onNodeWithTag("chat-input").performTextInput("Resposta")
        rule.runOnIdle { accepted = true }
        rule.onNodeWithContentDescription("Enviar").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals("Resposta", sent) }
    }

    @Test fun largeAccessibilityTextKeepsComposerUsable() {
        var draft by mutableStateOf("")
        var sent = ""
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.5f)) {
                MaterialTheme {
                    ChatComposer(content = draft, onContentChange = { draft = it },
                        canSend = true, blocked = false, uploading = false, recording = false,
                        onSend = { sent = draft }, onAudioAction = {}, onPickMedia = {}, onCamera = {})
                }
            }
        }
        rule.onNodeWithTag("chat-input").assertIsDisplayed().performTextInput("Olá, tudo bem?")
        rule.onNodeWithContentDescription("Enviar").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals("Olá, tudo bem?", sent) }
    }
}
