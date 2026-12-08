package com.afilishop.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.ProfileFrame
import com.afilishop.app.model.ProfileFrames
import com.afilishop.app.ui.components.FrameAvatarPreview
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ProfileFrameAvatarUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun savedFramesNeverRenderAndPhotoRemainsCircular() {
        val selection = mutableStateOf<ProfileFrame?>(null)
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                FrameAvatarPreview(null, selection.value,
                    Modifier.size(88.dp, 112.dp).testTag("frame-avatar"))
            }
        }
        val node = compose.onNodeWithTag("frame-avatar", useUnmergedTree = true)
        val baseline = node.captureToImage().toPixelMap()
        for (frame in ProfileFrames.all) {
            compose.runOnIdle { selection.value = frame }
            val photo = compose.onNodeWithTag("profile-frame-photo", useUnmergedTree = true)
            val bounds = photo.fetchSemanticsNode().boundsInRoot
            assertEquals(bounds.width, bounds.height, 1.5f)
            val current = node.captureToImage().toPixelMap()
            for (y in 0 until current.height step 4) for (x in 0 until current.width step 4) {
                assertEquals("Legacy frame must not change avatar: ${frame.id}", baseline[x,y], current[x,y])
            }
        }
    }
}
