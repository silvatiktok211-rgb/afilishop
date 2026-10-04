package com.afilishop.app

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Before
import org.junit.After
import com.afilishop.app.ui.AfiliShopApp
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import org.junit.Test

/** Read-only checks against the same public backend; never creates a session or changes user data. */
class NativePerformanceSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var repository: AfiliShopRepository
    private lateinit var screenModel: AfiliShopViewModel

    @Before fun startRealNativeRenderer() {
        rule.runOnUiThread {
            repository = AfiliShopRepository(rule.activity)
            screenModel = AfiliShopViewModel(repository)
        }
        rule.setContent {
            AfiliShopTheme(themeMode = ThemeMode.LIGHT) {
                AfiliShopApp(viewModel = screenModel)
            }
        }
    }

    @After fun releaseTestOnlyLifecycle() {
        if (::screenModel.isInitialized) rule.runOnUiThread { screenModel.viewModelScope.cancel() }
        if (::repository.isInitialized) repository.close()
    }

    private fun model(): AfiliShopViewModel = screenModel

    private fun shell(command: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
        ).use { it.readBytes() }
    }

    private fun waitForHome(vm: AfiliShopViewModel, includeVideos: Boolean = false) {
        try {
            rule.waitUntil(60_000) {
                vm.startupReady.value && vm.uiState.value.home.products.isNotEmpty() &&
                    (!includeVideos || vm.uiState.value.videos.isNotEmpty())
            }
        } catch (error: Throwable) {
            println("PERFORMANCE_SMOKE: startupReady=${vm.startupReady.value}, startupError=${vm.startupError.value}, error=${vm.uiState.value.error}, products=${vm.uiState.value.home.products.size}, videos=${vm.uiState.value.videos.size}")
            throw error
        }
    }

    @Test fun realHomeSearchVideosProfileAndLoginNavigation() {
        lateinit var vm: AfiliShopViewModel
        rule.runOnUiThread { vm = model() }
        waitForHome(vm, includeVideos = true)
        val initial = vm.uiState.value
        assertTrue(initial.home.categories.isNotEmpty())
        assertTrue(initial.home.banners.isNotEmpty())
        assertNull(initial.user)
        println("PERFORMANCE_SMOKE: products=${initial.home.products.size}, categories=${initial.home.categories.size}, banners=${initial.home.banners.size}, videos=${initial.videos.size}")

        val term = initial.home.products.first().title.split(" ").first { it.length >= 3 }
        rule.runOnUiThread {
            vm.search("sem resultado antigo 984762")
            vm.search(term)
        }
        rule.waitUntil(15_000) { !vm.uiState.value.isSearching && vm.uiState.value.query == term }
        assertTrue(vm.uiState.value.home.products.isNotEmpty())
        assertTrue(vm.uiState.value.home.products.all { it.title.contains(term, ignoreCase = true) })
        rule.runOnUiThread { vm.refresh(manualRefresh = true) }
        rule.waitUntil(30_000) { vm.uiState.value.query.isEmpty() && !vm.uiState.value.isSyncing && vm.uiState.value.home.products.size == initial.home.products.size }

        val synchronizedAt = vm.uiState.value.lastSyncedAt
        rule.onNodeWithContentDescription("Vídeos").performClick()
        rule.onNodeWithContentDescription("Início").performClick()
        assertEquals(initial.home.products.map { it.id }, vm.uiState.value.home.products.map { it.id })
        assertEquals(synchronizedAt, vm.uiState.value.lastSyncedAt)
        assertFalse(vm.uiState.value.isLoading)

        val creator = initial.videos.first { !it.userId.isNullOrBlank() }.userId!!
        rule.runOnUiThread { vm.loadSocialProfile(creator) }
        rule.waitUntil(30_000) { vm.uiState.value.socialProfile?.id == creator && !vm.uiState.value.isProfileLoading }
        assertEquals(creator, vm.uiState.value.socialProfile?.id)

        rule.onNodeWithContentDescription("Perfil").performClick()
        rule.onNodeWithText("Continuar com Google").assertIsDisplayed()
        println("PERFORMANCE_SMOKE: Home, latest search, clear search, tab retention, public profile and logged-out login navigation PASS")
    }

    @Test fun offlineRefreshAndNewViewModelRetainDiskContent() {
        lateinit var vm: AfiliShopViewModel
        rule.runOnUiThread { vm = model() }
        waitForHome(vm)
        val ids = vm.uiState.value.home.products.map { it.id }
        val connection = rule.activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        var offlineModel: AfiliShopViewModel? = null
        var offlineRepository: AfiliShopRepository? = null
        try {
            shell("cmd connectivity airplane-mode enable")
            shell("svc wifi disable")
            shell("svc data disable")
            rule.waitUntil(30_000) { connection.activeNetwork == null }
            rule.runOnUiThread { vm.refresh(forceRefresh = true, manualRefresh = true) }
            assertTrue(vm.uiState.value.home.products.isNotEmpty())
            rule.waitUntil(35_000) { !vm.uiState.value.isSyncing }
            assertEquals(ids, vm.uiState.value.home.products.map { it.id })
            assertTrue(vm.uiState.value.usingOfflineData || vm.uiState.value.error != null)

            rule.runOnUiThread {
                offlineRepository = AfiliShopRepository(rule.activity)
                offlineModel = AfiliShopViewModel(offlineRepository!!)
            }
            rule.waitUntil(5_000) { offlineModel!!.startupReady.value }
            assertEquals(ids, offlineModel!!.uiState.value.home.products.map { it.id })
            assertFalse(offlineModel!!.uiState.value.isLoading)
            println("PERFORMANCE_SMOKE: no network, content retained on forced refresh, fresh ViewModel opened from disk cache PASS")
        } finally {
            rule.runOnUiThread { offlineModel?.viewModelScope?.cancel() }
            offlineRepository?.close()
            shell("cmd connectivity airplane-mode disable")
            shell("svc data enable")
            shell("svc wifi enable")
        }
    }
}
