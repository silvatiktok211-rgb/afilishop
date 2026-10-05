package com.afilishop.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.AgeAccessStatus

@Composable
fun AgeAssuranceDialog(
    status: AgeAccessStatus,
    declaredBirthDate: String?,
    message: String,
    isChecking: Boolean,
    onSaveBirthDate: (String) -> Unit,
    onVerifyWithPlay: () -> Unit,
    onDismiss: () -> Unit,
) {
    var birthDate by remember(declaredBirthDate) {
        mutableStateOf(declaredBirthDate.orEmpty())
    }
    val hasBirthDate = !declaredBirthDate.isNullOrBlank()

    AlertDialog(
        onDismissRequest = {
            if (!isChecking && status != AgeAccessStatus.RESTRICTED_UNDER_18) onDismiss()
        },
        title = { Text("Confirmação de idade") },
        text = {
            Column {
                Text(message)
                if (!hasBirthDate && status != AgeAccessStatus.RESTRICTED_UNDER_18) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = birthDate,
                        onValueChange = { raw ->
                            birthDate = raw.filter(Char::isDigit).take(8).let { digits ->
                                buildString {
                                    digits.forEachIndexed { index, ch ->
                                        if (index == 4 || index == 6) append('-')
                                        append(ch)
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Data de nascimento") },
                        placeholder = { Text("AAAA-MM-DD") },
                        singleLine = true,
                        enabled = !isChecking,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        supportingText = {
                            Text("A idade é usada somente para liberar ou restringir recursos 18+.")
                        },
                    )
                }
            }
        },
        confirmButton = {
            when {
                status == AgeAccessStatus.RESTRICTED_UNDER_18 -> {
                    Button(onClick = onDismiss, enabled = !isChecking) {
                        Text("Entendi")
                    }
                }
                !hasBirthDate -> {
                    Button(
                        onClick = { onSaveBirthDate(birthDate) },
                        enabled = !isChecking && Regex("\\d{4}-\\d{2}-\\d{2}").matches(birthDate),
                    ) {
                        Text(if (isChecking) "Salvando…" else "Salvar data")
                    }
                }
                else -> {
                    Button(onClick = onVerifyWithPlay, enabled = !isChecking) {
                        Text(if (isChecking) "Verificando…" else "Verificar com Google Play")
                    }
                }
            }
        },
        dismissButton = {
            if (status != AgeAccessStatus.RESTRICTED_UNDER_18) {
                TextButton(onClick = onDismiss, enabled = !isChecking) {
                    Text("Agora não")
                }
            }
        },
    )
}
