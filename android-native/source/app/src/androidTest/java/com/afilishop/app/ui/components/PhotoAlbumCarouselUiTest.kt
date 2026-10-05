package com.afilishop.app.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class PhotoAlbumCarouselUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun horizontalSwipesChangeOnlyPhotosAndVerticalSwipesChangeThePost() {
        val photos = listOf(android.graphics.Color.RED, android.graphics.Color.GREEN, android.graphics.Color.BLUE)
            .mapIndexed { index, color ->
                val path = File(rule.activity.cacheDir, "carousel-fixture-$index.png")
                val bitmap = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                path.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
                path.toURI().toString()
            }
        var taps = 0
        var likes = 0
        var menus = 0
        var outerPage = 0
        var scrollEnabled by mutableStateOf(true)
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.DARK) {
                val feed = rememberPagerState(pageCount = { 2 })
                LaunchedEffect(feed.currentPage) { outerPage = feed.currentPage }
                VerticalPager(feed, modifier = Modifier.fillMaxSize().testTag("fixture-feed")) { post ->
                    if (post == 0) {
                        val transform = rememberTransformableState { _, _, _ -> }
                        PhotoAlbumCarousel(
                            publicationId = "fixture-post", imageUrls = photos,
                            mediaGestures = Modifier.feedMediaGestures("fixture-post", transform, { false },
                                onTap = { taps++ }, onDoubleTap = { likes++ }, onLongPress = { menus++ }),
                            userScrollEnabled = scrollEnabled,
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(Color.Black).testTag("next-post")) {
                            Text("Publicação de teste seguinte", color = Color.White)
                        }
                    }
                }
            }
        }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("1/3")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithTag("photo-album-position").assertTextEquals("2/3")
        rule.runOnIdle { assertEquals(0, outerPage); assertEquals(0, taps); assertEquals(0, likes) }
        // There is no timer tied to playback or elapsed time in the carousel.
        rule.mainClock.advanceTimeBy(20_000)
        rule.onNodeWithTag("photo-album-position").assertTextEquals("2/3")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("3/3")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeRight() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("2/3")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { click(center) }
        rule.waitUntil(5000) { taps == 1 }
        rule.runOnIdle { assertEquals(1, taps) }
        rule.onNodeWithTag("photo-album-pager").performTouchInput { doubleClick(center) }
        rule.runOnIdle { assertEquals(1, likes) }
        rule.onNodeWithTag("photo-album-pager").performTouchInput { longClick(center) }
        rule.runOnIdle { assertEquals(1, menus) }
        rule.runOnIdle { scrollEnabled = false }
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("2/3")
        rule.runOnIdle { scrollEnabled = true }
        rule.onNodeWithTag("fixture-feed").performTouchInput { swipeUp() }
        rule.onNodeWithTag("next-post").assertIsDisplayed()
        rule.runOnIdle { assertEquals(1, outerPage) }
        rule.onNodeWithTag("fixture-feed").performTouchInput { swipeDown() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("2/3")
        println("PHOTO_ALBUM_CAROUSEL: manual left/right, photo order, no timed advance, retained page, vertical feed, zoom gate and tap/double-tap/menu callbacks PASS")
    }

    @Test
    fun onePhotoCannotSwipeIntoAnotherPage() {
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.DARK) {
                val transform = rememberTransformableState { _, _, _ -> }
                Box(Modifier.width(320.dp).fillMaxHeight()) {
                    PhotoAlbumCarousel("single", listOf("file:///fixture-unavailable.png"),
                        Modifier.feedMediaGestures("single", transform, { false }, {}, {}, {}),
                        userScrollEnabled = true)
                }
            }
        }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("1/1")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("1/1")
        rule.onNodeWithTag("photo-album-pager").performTouchInput { swipeRight() }
        rule.onNodeWithTag("photo-album-position").assertTextEquals("1/1")
        rule.waitUntil(5000) { rule.onAllNodesWithText("Tentar carregar foto").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Tentar carregar foto").assertIsDisplayed()
        println("PHOTO_ALBUM_CAROUSEL: single photo and retry action remain stable at 320 dp PASS")
    }
}
