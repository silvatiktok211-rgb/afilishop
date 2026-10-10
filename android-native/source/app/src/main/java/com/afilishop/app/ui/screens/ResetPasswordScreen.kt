package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.R
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.AfiliButton
import com.afilishop.app.ui.components.AfiliTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResetPasswordScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Nova senha") }) }) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AsyncImage(R.drawable.afilishop_login_hero, null, Modifier.fillMaxWidth().height(180.dp))
                Text("Um novo começo", style = MaterialTheme.typography.headlineSmall)
                Text("Escolha uma nova senha para sua conta AfiliShop.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                AfiliTextField(
                    value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nova senha") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { visible = !visible }) {
                        Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (visible) "Ocultar senha" else "Mostrar senha")
                    } },
                )
                AfiliTextField(
                    value = confirmation, onValueChange = { confirmation = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Confirmar senha") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = confirmation.isNotEmpty() && confirmation != password,
                )
                AfiliButton(onClick = { viewModel.updatePassword(password, onDone) },
                    enabled = password.length >= 6 && password == confirmation && state.user != null,
                    modifier = Modifier.fillMaxWidth()) { Text("Salvar nova senha") }
                state.accountMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}
