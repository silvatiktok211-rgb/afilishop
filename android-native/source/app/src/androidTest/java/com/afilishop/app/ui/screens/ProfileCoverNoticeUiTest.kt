package com.afilishop.app.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertDoesNotExist
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

class ProfileCoverNoticeUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun leavingProfileConsumesNoticeAndDoesNotReplayWhenReturning() {
        val visible = mutableStateOf(true)
        val message = mutableStateOf<String?>("Capa atualizada.")
        var consumed = 0
        compose.setContent {
            if (visible.value) {
                val host = remember { SnackbarHostState() }
                ProfileCoverNotice(message.value, true, host) {
                    consumed++
                    if (message.value == it) message.value = null
                }
                SnackbarHost(host)
            }
        }
        compose.onNodeWithText("Capa atualizada.").assertExists()
        compose.runOnIdle { visible.value = false }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1, consumed); visible.value = true }
        compose.onNodeWithText("Capa atualizada.").assertDoesNotExist()
        compose.runOnIdle { message.value = "Capa atualizada." }
        compose.onNodeWithText("Capa atualizada.").assertExists()
        println("PROFILE_COVER_NOTICE: navigation consumes result once; new update still appears PASS")
    }
}
