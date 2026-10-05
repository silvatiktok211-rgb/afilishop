package com.afilishop.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.afilishop.app.model.SocialUser
import com.afilishop.app.ui.components.ProfileFrameProvider
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@Serializable
private data class PublicSocialSnapshot(
    val ownerId: String, val followers: List<SocialUser>, val following: List<SocialUser>,
    val relationshipStatesAreTestFixtures: Boolean,
)

class SocialUsersSheetUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun capturePanelWithPublicProfilesAndTestRelationships() {
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val snapshot = Json { ignoreUnknownKeys = true }.decodeFromString<PublicSocialSnapshot>(
            testContext.assets.open("public_social_snapshot.json").bufferedReader().use { it.readText() },
        )
        assertTrue("The screenshot uses users read from the existing public backend", snapshot.followers.isNotEmpty())
        assertTrue("Capture relationships are explicitly test-only", snapshot.relationshipStatesAreTestFixtures)
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        runBlocking {
            (snapshot.followers + snapshot.following).distinctBy { it.id }.take(18).map { user ->
                async {
                    user.avatarUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        SingletonImageLoader.get(appContext).execute(ImageRequest.Builder(appContext).data(url).build())
                    }
                }
            }.awaitAll()
        }
        var followers by mutableStateOf(true)
        var query by mutableStateOf("")
        var opened: String? = null
        var dismissed = false
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.DARK) {
                ProfileFrameProvider {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        SocialUsersPanel(
                            followers = followers, query = query,
                            rows = (if (followers) snapshot.followers else snapshot.following).filter {
                                query.isBlank() || it.displayName.orEmpty().contains(query, ignoreCase = true)
                            },
                            viewerId = snapshot.ownerId, loading = false, more = false,
                            error = null, pending = emptySet(), onDismiss = { dismissed = true },
                            onTab = { followers = it }, onQuery = { query = it }, onRetry = {},
                            onProfile = { opened = it }, onFollow = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        // Allow public frame selections and their original overlays to finish decoding.
        Thread.sleep(5000)
        rule.waitForIdle()
        rule.onNodeWithTag("social-tab-followers").assertIsSelected()
        capture("AfiliShop-Seguidores.png")
        rule.onNodeWithTag("social-tab-following").performClick().assertIsSelected()
        rule.onNodeWithTag("social-tab-followers").assertIsNotSelected()
        rule.waitForIdle()
        Thread.sleep(2000)
        capture("AfiliShop-Seguindo.png")
        rule.onNodeWithTag("social-tab-followers").performClick()
        val last = snapshot.followers.last()
        rule.onNodeWithTag("social-users-list").performScrollToNode(hasTestTag("social-profile-" + last.id))
        rule.onNodeWithTag("social-profile-" + last.id).assertIsDisplayed()
        val user = snapshot.followers.first { !it.displayName.isNullOrBlank() }
        rule.onNodeWithTag("social-users-list").performScrollToNode(hasTestTag("social-profile-" + user.id))
        val search = user.displayName!!.take(5)
        // Opening the soft keyboard must leave the search field usable.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        rule.onNodeWithTag("social-users-search").performClick()
        rule.waitUntil(30000) {
            automation.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        }
        rule.onNodeWithTag("social-users-search").assertIsDisplayed()
        rule.onNodeWithTag("social-users-search").performTextInput(search)
        rule.onNodeWithTag("social-users-search").assertTextContains(search)
        rule.onNodeWithTag("social-profile-" + user.id).assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(user.id, opened); assertFalse(dismissed) }
        rule.onNodeWithTag("social-users-search").performTextClearance()
        rule.onNodeWithTag("social-users-search").performTextInput("pesquisa sem resultados 9847")
        rule.onNodeWithText("Nenhum usuário encontrado.").assertIsDisplayed()
    }

    @Test
    fun followUnfollowPendingVerificationAndLongNamesKeepWorking() {
        val id = "00000000-0000-0000-0000-000000000001"
        var row by mutableStateOf(SocialUser(id, "Usuário com nome muito longo para o espaço do botão",
            bio = "Biografia extensa que precisa terminar com reticências em uma única linha",
            verificationType = "unrecognized"))
        var pending by mutableStateOf(emptySet<String>())
        var calls = 0
        var opened: String? = null
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.DARK) {
                SocialUsersPanel(true, "", listOf(row), "viewer", false, false, null, pending,
                    onDismiss = {}, onTab = {}, onQuery = {}, onRetry = {},
                    onProfile = { opened = it }, onFollow = { calls++; row = row.copy(following = !row.following) })
            }
        }
        rule.onNodeWithTag("social-follow-" + id).assertTextContains("Seguir").performClick()
        rule.onNodeWithTag("social-follow-" + id).assertTextContains("Seguindo").performClick()
        rule.runOnIdle { assertEquals(2, calls); pending = setOf(id) }
        rule.onNodeWithTag("social-follow-" + id).assertIsNotEnabled()
        val profile = rule.onNodeWithTag("social-profile-" + id).fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithTag("social-follow-" + id).fetchSemanticsNode().boundsInRoot
        assertTrue("Name/profile area cannot overlap the action", profile.right <= button.left)
        assertTrue("The action keeps a 48dp touch area", button.height >= 48 * rule.activity.resources.displayMetrics.density - 1)
        rule.onNodeWithContentDescription("Conta verificada").assertDoesNotExist()
        rule.runOnIdle { row = row.copy(verificationType = "verified") }
        rule.onNodeWithContentDescription("Conta verificada").assertExists()
        rule.onNodeWithTag("social-profile-" + id).performClick()
        rule.runOnIdle { assertEquals(id, opened) }
    }

    @Test
    fun enlargedTextKeepsButtonsBelowNamesAndSelfFollowHidden() {
        val originalScale = rule.activity.resources.configuration.fontScale
        val user = SocialUser("other", "Nome longo para conferir a fonte ampliada", bio = "Uma biografia longa de teste")
        try {
            // ModalBottomSheet owns an Android window: exercise its real resource configuration,
            // rather than a density override that only reaches the parent composition.
            setSystemFontScale(1.8f)
            rule.waitUntil(15000) { rule.activity.resources.configuration.fontScale >= 1.7f }
            rule.setContent {
                AfiliShopTheme(themeMode = ThemeMode.DARK) {
                    SocialUsersPanel(true, "", listOf(user, SocialUser("viewer", "Seu próprio perfil")),
                        "viewer", false, false, null, emptySet(),
                        onDismiss = {}, onTab = {}, onQuery = {}, onRetry = {}, onProfile = {}, onFollow = {})
                }
            }
            val profile = rule.onNodeWithTag("social-profile-other").fetchSemanticsNode().boundsInRoot
            val button = rule.onNodeWithTag("social-follow-other").fetchSemanticsNode().boundsInRoot
            assertTrue("Large text stacks the button without covering the name: profile=$profile button=$button",
                button.top >= profile.bottom)
            rule.onNodeWithTag("social-follow-viewer").assertDoesNotExist()
        } finally {
            setSystemFontScale(originalScale)
            rule.waitUntil(15000) { kotlin.math.abs(rule.activity.resources.configuration.fontScale - originalScale) < 0.01f }
        }
    }

    private fun setSystemFontScale(scale: Float) {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale $scale")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    @Test
    fun loadingErrorAndRetryStayAvailable() {
        var loading by mutableStateOf(true)
        var error by mutableStateOf<String?>(null)
        var retries = 0
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.DARK) {
                SocialUsersPanel(true, "", emptyList(), "viewer", loading, false, error, emptySet(),
                    onDismiss = {}, onTab = {}, onQuery = {}, onRetry = { retries++ }, onProfile = {}, onFollow = {})
            }
        }
        rule.onNodeWithTag("social-users-loading").assertExists()
        rule.runOnIdle { loading = false; error = "Não foi possível carregar a lista." }
        rule.onNodeWithText("Tentar novamente").performClick()
        rule.runOnIdle { assertEquals(1, retries); error = null }
        rule.onNodeWithText("Nenhum usuário encontrado.").assertIsDisplayed()
    }

    private fun capture(name: String) {
        val bitmap = rule.onNodeWithTag("social-users-sheet").captureToImage().asAndroidBitmap()
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        // Gradle removes the test app after instrumentation. Keep native pixels in shared
        // emulator storage so adb pull can retrieve them after that cleanup.
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                android.os.Environment.DIRECTORY_PICTURES + "/AfiliShopCapture/")
            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = appContext.contentResolver
        val uri = checkNotNull(resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        checkNotNull(resolver.openOutputStream(uri)).use {
            assertTrue("Native PNG compression must succeed", bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        values.clear()
        values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }
}
