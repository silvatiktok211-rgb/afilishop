package com.afilishop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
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
    onVerifyIdentity: () -> Unit,
    onContinueReadOnly: () -> Unit,
) {
    var birthDate by remember { mutableStateOf("") }
    val orange = Color(0xFFFF7900)
    val ink = Color(0xFF18171D)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFFFFF4E9),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(100.dp).background(Color(0xFFFFD6A5), RoundedCornerShape(50.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("🧑‍🚀", fontSize = 56.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Confirmação de idade",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))

            val description = when (state) {
                AgeCheckState.CHECKING ->
                    "Estamos verificando o estado de idade desta conta."
                AgeCheckState.NEEDS_BIRTH_DATE ->
                    "Informe sua data de nascimento. Depois de confirmada, ela não poderá ser alterada pelo aplicativo."
                AgeCheckState.NEEDS_PLAY_VERIFICATION ->
                    "Sua data foi registrada. Agora conclua a verificação segura de identidade para liberar os recursos 18+."
                AgeCheckState.VERIFICATION_REQUIRED ->
                    "Conclua a verificação de identidade para liberar os recursos sociais e demais recursos 18+."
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
                color = Color(0xFF67656D),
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
                                    if (index == 2 || index == 4) append('/')
                                    append(ch)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFFFFD5B1), RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        label = { Text("Data de nascimento") },
                        placeholder = { Text("DD / MM / AAAA") },
                        leadingIcon = {
                            androidx.compose.material3.Icon(
                                Icons.Default.DateRange,
                                contentDescription = null,
                                tint = orange,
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
                        onClick = {
                            val parts = birthDate.split("/")
                            if (parts.size == 3) onSubmitBirthDate("${parts[2]}-${parts[1]}-${parts[0]}")
                        },
                        enabled = !isChecking && Regex("\\d{2}/\\d{2}/\\d{4}").matches(birthDate),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Text(if (isChecking) "Salvando…" else "Continuar", fontWeight = FontWeight.Bold)
                    }
                }

                AgeCheckState.NEEDS_PLAY_VERIFICATION,
                AgeCheckState.VERIFICATION_REQUIRED -> {
                    Button(
                        onClick = onVerifyIdentity,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isChecking) "Abrindo verificação…" else "Verificar documento e idade")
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
            Spacer(Modifier.height(30.dp))
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                listOf("🛡️" to "Seguro", "⚡" to "Rápido", "😊" to "Simples").forEach { (symbol, label) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(symbol, fontSize = 26.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(label, color = ink, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
