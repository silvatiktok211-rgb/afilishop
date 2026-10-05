package com.afilishop.app.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afilishop.app.notifications.TrackVisibleConversation
import com.afilishop.app.notifications.VisibleConversation
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals

class ProfileCoverNoticeUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun conversationPresenceFollowsResumePauseAndNavigation() {
        val id = "11111111-1111-4111-8111-111111111111"
        val route = "conversation/$id"
        val shown = mutableStateOf(true)
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        compose.runOnIdle { owner.registry.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (shown.value) TrackVisibleConversation(id, "viewer")
            }
        }
        compose.runOnIdle {
            assertTrue(VisibleConversation.isVisible(route))
            owner.registry.currentState = Lifecycle.State.CREATED
            assertFalse(VisibleConversation.isVisible(route))
            owner.registry.currentState = Lifecycle.State.RESUMED
            assertTrue(VisibleConversation.isVisible(route))
            shown.value = false
        }
        compose.runOnIdle { assertFalse(VisibleConversation.isVisible(route)) }
        compose.runOnIdle { shown.value = true }
        compose.runOnIdle { assertTrue(VisibleConversation.isVisible(route)); shown.value = false }
        compose.runOnIdle { assertFalse(VisibleConversation.isVisible(route)) }
        println("CHAT_VISIBILITY: resume/pause and navigation toggle suppression without persistent mute PASS")
    }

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
