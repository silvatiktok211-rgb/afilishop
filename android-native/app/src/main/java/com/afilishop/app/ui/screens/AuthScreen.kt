package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel

enum class AuthMode { LOGIN, SIGN_UP, RECOVER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text(when (mode) { AuthMode.SIGN_UP -> "Criar conta"; AuthMode.RECOVER -> "Recuperar senha"; else -> "Entrar" }) }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(when (mode) {
                AuthMode.SIGN_UP -> "Faça parte da comunidade AfiliShop."
                AuthMode.RECOVER -> "Informe seu e-mail e enviaremos um link seguro para redefinir sua senha."
                else -> "Entre para salvar favoritos, seguir criadores e acessar sua área VIP."
            })
            if (mode == AuthMode.SIGN_UP) OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
            OutlinedTextField(value = email, onValueChange = { email = it }, modifier = Modifier.fillMaxWidth(), label = { Text("E-mail") }, singleLine = true)
            if (mode != AuthMode.RECOVER) OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Senha") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Button(
                onClick = {
                    when (mode) {
                        AuthMode.SIGN_UP -> viewModel.signUp(email.trim(), password, name.trim(), onDone)
                        AuthMode.RECOVER -> viewModel.requestPasswordReset(email.trim())
                        AuthMode.LOGIN -> viewModel.signIn(email.trim(), password, onDone)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading && email.isNotBlank() && (mode == AuthMode.RECOVER || password.length >= 6)
            ) { Text(when (mode) { AuthMode.SIGN_UP -> "Criar conta"; AuthMode.RECOVER -> "Enviar link"; else -> "Entrar" }) }
            state.authMessage?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.primary) }
            if (mode == AuthMode.LOGIN) TextButton(onClick = { mode = AuthMode.RECOVER; viewModel.clearMessage() }) { Text("Esqueci minha senha") }
            TextButton(onClick = { mode = if (mode == AuthMode.SIGN_UP) AuthMode.LOGIN else AuthMode.SIGN_UP; viewModel.clearMessage() }) {
                Text(if (mode == AuthMode.SIGN_UP) "Já tenho uma conta" else "Ainda não tenho uma conta")
            }
            if (mode == AuthMode.RECOVER) TextButton(onClick = { mode = AuthMode.LOGIN; viewModel.clearMessage() }) { Text("Voltar para o login") }
        }
    }
}
