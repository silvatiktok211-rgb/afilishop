package com.afilishop.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

/** Exercises the complete app entry point, not a replacement camera-only Activity. */
class CompleteAppSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun completeAppKeepsAccountAndLoginAfterRecreation() {
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Conta").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Conta").performClick()
        compose.onNodeWithText("Entrar ou criar conta").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Continuar com Google").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Continuar com Google").assertIsDisplayed()
        compose.onNodeWithText("Esqueci minha senha").assertExists()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Continuar com Google").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Continuar com Google").assertIsDisplayed()
    }
}
