package com.afilishop.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.AgeAccessStatus

@Composable
fun AgeAssuranceDialog(
    status: AgeAccessStatus,
    message: String,
    isChecking: Boolean,
    onVerifyWithPlay: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (!isChecking && status != AgeAccessStatus.RESTRICTED_UNDER_18) onDismiss()
        },
        title = { Text("Confirmação de idade") },
        text = {
            Column {
                Text(message)
                if (status != AgeAccessStatus.RESTRICTED_UNDER_18) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "A confirmação é feita pela sua conta do Google Play. O AfiliShop não pede sua data de nascimento nesta tela.",
                    )
                }
            }
        },
        confirmButton = {
            when (status) {
                AgeAccessStatus.RESTRICTED_UNDER_18 -> {
                    Button(onClick = onDismiss, enabled = !isChecking) {
                        Text("Entendi")
                    }
                }
                else -> {
                    Button(onClick = onVerifyWithPlay, enabled = !isChecking) {
                        Text(if (isChecking) "Verificando…" else "Confirmar com Google Play")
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
