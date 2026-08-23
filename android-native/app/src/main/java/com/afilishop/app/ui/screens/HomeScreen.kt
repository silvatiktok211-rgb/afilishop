package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.afilishop.app.ui.AfiliShopViewModel

/**
 * Entrada oficial da Home Android.
 *
 * A implementação fica em [NativeHomeParityScreen] para manter a regra de
 * paridade: o app é nativo, mas lê o mesmo conteúdo e as mesmas configurações
 * usadas pela AfiliShop web/ADM.
 */
@Composable
fun HomeScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProduct: (String) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    NativeHomeParityScreen(
        viewModel = viewModel,
        padding = padding,
        onProduct = onProduct,
        onSearch = onSearch,
        onNotifications = onNotifications,
    )
}
