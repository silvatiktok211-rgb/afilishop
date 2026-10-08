package com.afilishop.app.ui.screens

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityProfile
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import com.afilishop.app.ui.theme.conversationTypography
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime

class MessageLayoutUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val profile = CommunityProfile(
        "00000000-0000-0000-0000-000000000002",
        displayName = "Nome muito longo de um usuário verificado para testar alinhamento",
        verificationType = "verified",
    )

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun realKeyboardKeepsShortAndLongConversationsNextToComposer() {
        rule.activityRule.scenario.onActivity {
            it.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.setDecorFitsSystemWindows(it.window, Build.VERSION.SDK_INT < 35)
        }
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        val repository = CommunityRepository(rule.activity)
        var width by mutableStateOf(360.dp)
        var fontScale by mutableFloatStateOf(1f)
        var draft by mutableStateOf("")
        var messages by mutableStateOf(listOf(message("1", "Olá"), message("2", "Tudo bem?", true)))
        var sent = 0
        var media = 0
        var camera = 0
        var audio = 0
        rule.setContent {
            val actual = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(actual.density, fontScale)) {
                AfiliShopTheme(themeMode = ThemeMode.DARK) {
                    MaterialTheme(typography = conversationTypography()) {
                        // Same nested Scaffold and parent padding as the actual app route.
                        Scaffold { parent ->
                            Box(Modifier.fillMaxHeight().widthIn(max = width)) {
                                MessagingScaffold(parent, Color(0xFF050505), topBar = {
                                    TopAppBar(
                                        windowInsets = WindowInsets(0, 0, 0, 0),
                                        title = { ConversationIdentity(profile, profile.id, false) {} },
                                        navigationIcon = { IconButton({}) { Icon(Icons.Default.ArrowBack, "Voltar") } },
                                        actions = { IconButton({}) { Icon(Icons.Default.MoreVert, "Opções") } },
                                    )
                                }) { inner ->
                                    Column(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) {
                                        ConversationTimeline(messages, "me", rememberLazyListState(),
                                            Modifier.weight(1f).fillMaxWidth()) { item, own ->
                                            MessageBubble(item, own, repository, {}, {}, onDeleted = {})
                                        }
                                        ChatComposer(draft, { draft = it }, true, false, false, false,
                                            recording = false,
                                            onSend = { sent++; draft = "" },
                                            onAudioAction = { audio++ },
                                            onPickMedia = { media++ },
                                            onCamera = { camera++ })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        try {
            rule.onNodeWithTag("chat-message-2").assertIsDisplayed()
            assertConversationGap()
            rule.onNodeWithTag("chat-input").performClick()
            rule.waitUntil(30000) { keyboardBounds() != null }
            rule.waitForIdle()
            assertKeyboardGap()
            assertConversationGap()
            capture("AfiliShop-Chat-Teclado-Teste.png")
            for ((nextWidth, nextScale) in listOf(320.dp to 1f, 320.dp to 1.5f, 360.dp to 1.3f)) {
                rule.runOnIdle { width = nextWidth; fontScale = nextScale }
                rule.waitForIdle()
                rule.onNodeWithTag("chat-input").assertIsDisplayed()
                rule.onNodeWithContentDescription("Anexos e câmera").assertIsDisplayed()
                rule.onNodeWithContentDescription("Emoji").assertIsDisplayed()
                assertKeyboardGap()
                assertConversationGap()
            }
            rule.runOnIdle {
                fontScale = 1f
                messages = (1..45).map { message(it.toString(), "Mensagem de teste $it", it % 2 == 0) }
            }
            rule.waitForIdle()
            rule.onNodeWithTag("chat-message-45").assertIsDisplayed()
            assertConversationGap()
            rule.onNodeWithTag("chat-input").performTextInput("Texto de teste\nsegunda linha\nterceira linha")
            rule.onNodeWithTag("chat-input").assertTextContains("segunda linha", substring = true)
            rule.waitForIdle()
            assertKeyboardGap()
            assertConversationGap()
            rule.onNodeWithContentDescription("Enviar").performClick()
            rule.runOnIdle { assertEquals(1, sent); assertEquals("", draft) }
            rule.onNodeWithContentDescription("Anexos e câmera").performClick()
            rule.onNodeWithText("Fotos e vídeos").performClick()
            rule.onNodeWithContentDescription("Anexos e câmera").performClick()
            rule.onNodeWithText("Câmera").performClick()
            rule.onNodeWithContentDescription("Gravar áudio").performClick()
            rule.runOnIdle { assertEquals(1, media); assertEquals(1, camera); assertEquals(1, audio) }
            println("MESSAGE_LAYOUT: API ${Build.VERSION.SDK_INT}; real IME, short/45-message history, 320/360 dp, font 1.0/1.3/1.5, multiline composer and action callbacks PASS")
        } finally { repository.close() }
    }

    @Test
    fun longNamesAndScrollableFiltersRemainAlignedAtLargeFont() {
        var tab by mutableStateOf(CommunityTab.ALL)
        var opened = false
        val conversation = CommunityConversation(
            "layout", "me", profile.id, "accepted", null, OffsetDateTime.now().toString(),
            "Uma mensagem de teste extensa", profile.id, true, 9, profile,
        )
        rule.setContent {
            val actual = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(actual.density, 1.5f)) {
                AfiliShopTheme(themeMode = ThemeMode.DARK) {
                    Column(Modifier.width(320.dp).testTag("messages-fixture")) {
                        CommunityFilters(tab, 99, 9, 3) { tab = it }
                        ConversationRow(conversation, "me", false, false, { opened = true }, {})
                    }
                }
            }
        }
        rule.onNodeWithText("Solicitações").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(CommunityTab.REQUESTS, tab) }
        val name = rule.onNodeWithTag("conversation-name-layout", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val time = rule.onNodeWithTag("conversation-time-layout", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val verification = rule.onNodeWithContentDescription("Conta verificada", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Long name cannot overlap verification", name.right <= verification.left)
        assertTrue("Verification cannot overlap time", verification.right <= time.left)
        rule.onNodeWithContentDescription("Conta verificada", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("conversation-row-layout").performClick()
        rule.runOnIdle { assertTrue(opened) }
        println("MESSAGE_LAYOUT: long name, verified badge, timestamp and all filters stay usable at 320 dp / 1.5 font PASS")
    }

    private fun message(id: String, text: String, own: Boolean = false) = CommunityMessage(
        id, "layout-fixture", if (own) "me" else profile.id, text, "2026-10-05T00:00:00Z",
    )

    private fun assertConversationGap() {
        val composer = rule.onNodeWithTag("chat-composer").fetchSemanticsNode().boundsInRoot
        val lastId = if (rule.onAllNodesWithTag("chat-message-45").fetchSemanticsNodes().isNotEmpty()) "45" else "2"
        val last = rule.onNodeWithTag("chat-message-$lastId").fetchSemanticsNode().boundsInRoot
        val density = rule.density.density
        assertTrue("Last message must sit next to the composer, gap=${composer.top-last.bottom}",
            composer.top - last.bottom in 0f..(16f*density))
    }

    private fun keyboardBounds(): Rect? = automation.windows
        .firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        ?.let { window -> Rect().also { window.getBoundsInScreen(it) } }

    private fun assertKeyboardGap() {
        val keyboard = requireNotNull(keyboardBounds())
        val composer = rule.onNodeWithTag("chat-composer").fetchSemanticsNode().boundsInWindow
        assertTrue("Composer must meet the IME without extra inset, bottom=${composer.bottom} keyboard=${keyboard.top}",
            kotlin.math.abs(keyboard.top - composer.bottom) <= 12f*rule.density.density)
    }

    private fun capture(name: String) {
        val image = automation.takeScreenshot()
        if (Build.VERSION.SDK_INT < 29) {
            val directory = File(rule.activity.cacheDir, "AfiliShopCapture").apply { mkdirs() }
            File(directory, name).outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } else {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AfiliShopCapture/")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = rule.activity.contentResolver
            val uri = checkNotNull(resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            checkNotNull(resolver.openOutputStream(uri)).use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        image.recycle()
    }
}
