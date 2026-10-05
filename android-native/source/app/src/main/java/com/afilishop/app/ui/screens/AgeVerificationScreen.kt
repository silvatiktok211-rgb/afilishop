package com.afilishop.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.data.GooglePlayAgeVerificationProvider
import com.afilishop.app.model.AgeAccessStatus
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Explicit 18+ gate for social/creator/financial features.
 * Public catalog/video reading can continue outside this screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgeVerificationScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onVerified: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val provider = remember(context.applicationContext) {
        GooglePlayAgeVerificationProvider(context.applicationContext)
    }
    val scope = rememberCoroutineScope()
    var birthDate by remember(state.declaredBirthDate) {
        mutableStateOf(state.declaredBirthDate.orEmpty())
    }
    var localMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.ageAccessStatus) {
        if (state.ageAccessStatus == AgeAccessStatus.VERIFIED_18_PLUS) {
            onVerified()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Confirmar idade") },
                navigationIcon = {
                    OutlinedButton(onClick = onBack) {
                        Text("Voltar")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(inner)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                "Proteção de idade",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Os recursos sociais, de criador e financeiros do AfiliShop são para pessoas com 18 anos ou mais. Sua idade não é usada para personalizar o feed, anúncios ou recomendações.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(22.dp))

            OutlinedTextField(
                value = birthDate,
                onValueChange = { raw ->
                    val digits = raw.filter(Char::isDigit).take(8)
                    birthDate = buildString {
                        digits.forEachIndexed { index, char ->
                            if (index == 4 || index == 6) append('-')
                            append(char)
                        }
                    }
                    localMessage = null
                },
                label = { Text("Data de nascimento") },
                placeholder = { Text("AAAA-MM-DD") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                enabled = !state.isAgeChecking &&
                    state.ageAccessStatus != AgeAccessStatus.RESTRICTED_UNDER_18,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(12.dp))

            if (state.declaredBirthDate != birthDate || state.declaredBirthDate.isNullOrBlank()) {
                Button(
                    onClick = {
                        val parsed = runCatching { LocalDate.parse(birthDate) }.getOrNull()
                        when {
                            parsed == null || parsed.isAfter(LocalDate.now()) -> {
                                localMessage = "Informe uma data de nascimento válida."
                            }
                            parsed.isBefore(LocalDate.now().minusYears(125)) -> {
                                localMessage = "Confira a data de nascimento informada."
                            }
                            else -> {
                                viewModel.setDeclaredBirthDate(birthDate)
                            }
                        }
                    },
                    enabled = !state.isAgeChecking && birthDate.length == 10,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Salvar data de nascimento")
                }
            } else if (
                state.ageAccessStatus != AgeAccessStatus.RESTRICTED_UNDER_18 &&
                state.ageAccessStatus != AgeAccessStatus.VERIFIED_18_PLUS
            ) {
                Button(
                    onClick = {
                        val host = activity
                        if (host == null) {
                            viewModel.reportAgeVerificationError(
                                "Não foi possível abrir a confirmação do Google Play agora.",
                            )
                            return@Button
                        }
                        scope.launch {
                            provider.request(host)
                                .onSuccess { signal ->
                                    viewModel.submitPlayAgeSignal(signal)
                                }
                                .onFailure {
                                    viewModel.reportAgeVerificationError(
                                        "Não foi possível confirmar sua idade pelo Google Play agora.",
                                    )
                                }
                        }
                    },
                    enabled = !state.isAgeChecking,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Confirmar com Google Play")
                }
            }

            if (state.isAgeChecking) {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator()
            }

            val message = localMessage ?: state.ageGateMessage
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }

            if (state.ageAccessStatus == AgeAccessStatus.VERIFICATION_REQUIRED) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { context.openPlayStore() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Abrir Google Play")
                }
                Text(
                    "Conclua a confirmação de idade na Google Play Store e depois volte para tentar novamente.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (state.ageAccessStatus == AgeAccessStatus.RESTRICTED_UNDER_18) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais.",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (state.ageAccessStatus == AgeAccessStatus.VERIFIED_18_PLUS) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Idade confirmada. Recursos sociais liberados.",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openPlayStore() {
    val intents = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.afilishop.app")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.afilishop.app")),
    )
    intents.firstOrNull { runCatching { startActivity(it); true }.getOrDefault(false) }
}
