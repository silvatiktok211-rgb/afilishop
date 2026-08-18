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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var signUp by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text(if (signUp) "Criar conta" else "Entrar") }) }) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(if (signUp) "Faça parte da comunidade AfiliShop." else "Entre para salvar favoritos, seguir criadores e acessar sua área VIP.")
            if (signUp) OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
            OutlinedTextField(value = email, onValueChange = { email = it }, modifier = Modifier.fillMaxWidth(), label = { Text("E-mail") }, singleLine = true)
            OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Senha") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Button(
                onClick = {
                    if (signUp) viewModel.signUp(email, password, name, onDone) else viewModel.signIn(email, password, onDone)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading && email.isNotBlank() && password.length >= 6
            ) { Text(if (signUp) "Criar conta" else "Entrar") }
            state.authMessage?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.primary) }
            TextButton(onClick = { signUp = !signUp; viewModel.clearMessage() }) {
                Text(if (signUp) "Já tenho uma conta" else "Ainda não tenho uma conta")
            }
        }
    }
}
