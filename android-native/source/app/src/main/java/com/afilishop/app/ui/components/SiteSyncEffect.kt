package com.afilishop.app.ui.components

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
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Mantém o aplicativo alinhado ao site sem recarregar a interface inteira.
 *
 * A mesma conta e as mesmas tabelas do Supabase são consultadas quando o app
 * volta ao primeiro plano e, enquanto ele permanece aberto, em intervalos
 * curtos. Uma sincronização em andamento nunca é duplicada.
 */
@Composable
fun SiteSyncEffect(
    viewModel: AfiliShopViewModel,
    intervalMillis: Long = 30_000L,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME,
                -> {
                    foreground = true
                    viewModel.syncWithSite()
                }

                Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(foreground, intervalMillis) {
        if (!foreground) return@LaunchedEffect
        while (isActive) {
            delay(intervalMillis)
            viewModel.syncWithSite()
        }
    }
}
