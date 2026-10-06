package com.afilishop.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.AgeCheckState

@Composable
fun CheckingAgeScreen(
    state: AgeCheckState,
    message: String?,
    isChecking: Boolean,
    onSubmitBirthDate: (String) -> Unit,
    onVerifyWithPlay: () -> Unit,
    onContinueReadOnly: () -> Unit,
) {
    var birthDate by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Confirmação de idade",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))

            val description = when (state) {
                AgeCheckState.CHECKING ->
                    "Estamos verificando o estado de idade desta conta."
                AgeCheckState.NEEDS_BIRTH_DATE ->
                    "Informe sua data de nascimento. Depois de confirmada, ela não poderá ser alterada pelo aplicativo."
                AgeCheckState.NEEDS_PLAY_VERIFICATION ->
                    "Sua data foi registrada. Agora confirme sua faixa etária pela sua conta do Google Play."
                AgeCheckState.VERIFICATION_REQUIRED ->
                    "O Google Play precisa concluir a verificação da sua conta antes de liberar os recursos sociais."
                AgeCheckState.RESTRICTED_UNDER_13 ->
                    "Esta conta está na faixa de idade abaixo de 13 anos. Os recursos sociais, de criador, afiliados e financeiros ficam bloqueados."
                AgeCheckState.RESTRICTED_13_17,
                AgeCheckState.RESTRICTED_UNDER_18 ->
                    "Esta conta está abaixo de 18 anos. Os recursos sociais, de criador, afiliados e financeiros ficam bloqueados."
                AgeCheckState.VERIFIED_18_PLUS ->
                    "Idade confirmada."
            }
            Text(
                message?.takeIf { it.isNotBlank() } ?: description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(22.dp))

            when (state) {
                AgeCheckState.CHECKING -> {
                    CircularProgressIndicator()
                }

                AgeCheckState.NEEDS_BIRTH_DATE -> {
                    OutlinedTextField(
                        value = birthDate,
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit).take(8)
                            birthDate = buildString {
                                digits.forEachIndexed { index, ch ->
                                    if (index == 4 || index == 6) append('-')
                                    append(ch)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Data de nascimento") },
                        placeholder = { Text("AAAA-MM-DD") },
                        leadingIcon = {
                            androidx.compose.material3.Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        supportingText = {
                            Text("Usada somente para segurança e controle de acesso por idade.")
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onSubmitBirthDate(birthDate) },
                        enabled = !isChecking && Regex("\\d{4}-\\d{2}-\\d{2}").matches(birthDate),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isChecking) "Salvando…" else "Continuar")
                    }
                }

                AgeCheckState.NEEDS_PLAY_VERIFICATION,
                AgeCheckState.VERIFICATION_REQUIRED -> {
                    Button(
                        onClick = onVerifyWithPlay,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isChecking) "Verificando…" else "Confirmar com Google Play")
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onContinueReadOnly,
                        enabled = !isChecking,
                    ) {
                        Text("Continuar somente leitura")
                    }
                }

                AgeCheckState.RESTRICTED_UNDER_13,
                AgeCheckState.RESTRICTED_13_17,
                AgeCheckState.RESTRICTED_UNDER_18 -> {
                    Button(
                        onClick = onContinueReadOnly,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Continuar somente leitura")
                    }
                }

                AgeCheckState.VERIFIED_18_PLUS -> Unit
            }
        }
    }
}
