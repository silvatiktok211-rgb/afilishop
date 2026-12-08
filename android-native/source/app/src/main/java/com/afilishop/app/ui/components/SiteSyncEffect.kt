package com.afilishop.app.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import com.afilishop.app.data.CommunityRepository
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val SITE_SYNC_INTERVAL_MS = 300_000L
private const val BACKGROUND_SYNC_MIN_INTERVAL_MS = 60_000L

/**
 * Mantém o aplicativo alinhado ao site sem competir com a navegação por rede.
 *
 * O ViewModel já carrega conteúdo local/cached no arranque e faz o refresh inicial.
 * Por isso não repetimos uma sincronização completa em ON_START + ON_RESUME.
 * A sincronização acontece após uma volta real do background e existe um fallback
 * periódico espaçado enquanto o usuário permanece no aplicativo.
 */
@Composable
fun SiteSyncEffect(
    viewModel: AfiliShopViewModel,
    intervalMillis: Long = SITE_SYNC_INTERVAL_MS,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = LocalContext.current.applicationContext
    var foreground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
    }
    var backgroundStartedAt by remember(lifecycleOwner) { mutableStateOf(0L) }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    foreground = true
                    val now = SystemClock.elapsedRealtime()
                    val backgroundDuration = if (backgroundStartedAt > 0L) {
                        now - backgroundStartedAt
                    } else {
                        0L
                    }
                    backgroundStartedAt = 0L

                    // Trocas rápidas de app, permissões, câmera e seletores do Android
                    // não devem disparar outra sincronização completa.
                    if (backgroundDuration >= BACKGROUND_SYNC_MIN_INTERVAL_MS) {
                        viewModel.syncWithSite()
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    foreground = false
                    backgroundStartedAt = SystemClock.elapsedRealtime()
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Use the existing authenticated presence RPC on every foreground tab.
    // Cancelling this effect stops the heartbeat when the app is backgrounded.
    LaunchedEffect(foreground, viewModel, appContext) {
        if (!foreground) return@LaunchedEffect
        viewModel.uiState.map { it.user?.id }.distinctUntilChanged().collectLatest { userId ->
            if (userId.isNullOrBlank()) return@collectLatest
            val presence = CommunityRepository(appContext)
            try {
                while (currentCoroutineContext().isActive) {
                    presence.touchLastSeen(userId)
                    delay(30_000L)
                }
            } finally {
                presence.close()
            }
        }
    }

    LaunchedEffect(foreground, viewModel) {
        while (foreground && isActive) {
            try {
                viewModel.observeDeletedVideos()
                break
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) { delay(10_000L) }
        }
    }

    LaunchedEffect(foreground, intervalMillis, viewModel) {
        if (!foreground) return@LaunchedEffect
        while (isActive) {
            delay(intervalMillis)
            viewModel.syncWithSite()
        }
    }
}
