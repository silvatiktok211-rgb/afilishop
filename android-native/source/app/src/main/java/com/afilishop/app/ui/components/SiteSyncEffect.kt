package com.afilishop.app.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val SITE_SYNC_INTERVAL_MS = 300_000L
private const val BACKGROUND_SYNC_MIN_INTERVAL_MS = 60_000L

/**
 * Mantém o aplicativo alinhado ao site sem competir com a navegação por rede.
 *
 * O ViewModel já carrega conteúdo local/cached no arranque e faz o refresh inicial.
 * Por isso não repetimos uma sincronização completa em ON_START + ON_RESUME.
 * A sincronização acontece após uma volta real do background e existe um fallback
 * periódico espaçado enquanto o usuário permanece no aplicativo.
 *
 * A conta privada é carregada assim que o mesmo user.id salvo é restaurado localmente.
 * Isso evita que uma conta existente pareça nova/vazia enquanto a validação online da
 * sessão ainda está em andamento. A sincronização posterior apenas reconcilia os dados.
 */
@Composable
fun SiteSyncEffect(
    viewModel: AfiliShopViewModel,
    intervalMillis: Long = SITE_SYNC_INTERVAL_MS,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val startupReady by viewModel.startupReady.collectAsStateWithLifecycle()
    val restoredUserId = state.user?.id
    var foreground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
    }
    var backgroundStartedAt by remember(lifecycleOwner) { mutableStateOf(0L) }

    // Assim que o splash libera a interface, faça uma reconciliação imediata.
    // Se o carregamento inicial falhou ou demorou, esta segunda chance acontece
    // em segundos — não apenas no intervalo periódico de 5 minutos.
    LaunchedEffect(startupReady, foreground, viewModel) {
        if (startupReady && foreground) {
            delay(1_200L)
            viewModel.syncWithSite()
        }
    }

    // Existing account first: once the encrypted local session restores the same user.id,
    // begin loading profile, VIP/admin, conversations and the rest of the private state.
    // This does not create users and does not call signUp.
    LaunchedEffect(restoredUserId, viewModel) {
        if (!restoredUserId.isNullOrBlank()) {
            viewModel.loadAccountData()
        }
    }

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

    LaunchedEffect(foreground, intervalMillis, viewModel) {
        if (!foreground) return@LaunchedEffect
        while (isActive) {
            delay(intervalMillis)
            viewModel.syncWithSite()
        }
    }
}
