package com.afilishop.app.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.afilishop.app.media.PhotoDraft
import com.afilishop.app.media.movePhoto
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PhotoDraftPreviewUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun draft(id: String) = PhotoDraft(id, "source-$id", "file:///photo-$id.jpg")

    @Test fun pagesAdvanceOnlyByHorizontalSwipe() {
        rule.setContent { PhotoDraftPreview(listOf(draft("a"), draft("b"), draft("c"))) }
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("1/3")
        rule.onNodeWithTag("photo-draft-pager").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("2/3")
        rule.mainClock.advanceTimeBy(20_000)
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("2/3")
        rule.onNodeWithTag("photo-draft-pager").performTouchInput { swipeRight() }
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("1/3")
    }

    @Test fun reorderKeepsTheEditedPhotoAndRemovalShowsItsNeighbor() {
        var photos by mutableStateOf(listOf(draft("a"), draft("b"), draft("c")))
        rule.setContent {
            PhotoDraftPreview(photos, editable = true,
                onMove = { id, offset -> photos = photos.movePhoto(id, offset) },
                onRemove = { id -> photos = photos.filterNot { it.id == id } })
        }
        rule.onNodeWithContentDescription("Mover foto depois").performClick()
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(listOf("b", "a", "c"), photos.map { it.id }) }
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("2/3")
        rule.onNodeWithContentDescription("Remover foto").performClick()
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(listOf("b", "c"), photos.map { it.id }) }
        rule.onNodeWithTag("photo-draft-position").assertTextEquals("2/2")
    }
}
