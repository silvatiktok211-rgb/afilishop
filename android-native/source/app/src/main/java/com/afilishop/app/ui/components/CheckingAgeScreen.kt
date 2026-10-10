package com.afilishop.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.afilishop.app.R
import com.afilishop.app.model.AgeCheckState
import com.afilishop.app.model.formatAgeBirthDateInput
import com.afilishop.app.model.ageBirthDateForSubmission

private val AgeOrange = Color(0xFFFF7900)
private val AgeInk = Color(0xFF18171D)
private val AgeMuted = Color(0xFF67656D)
private val AgeCream = Color(0xFFFFF4E9)
private val AgeBorder = Color(0xFFFFD5B1)
private val AgeFont = FontFamily(
    Font(R.font.tiktok_sans_regular, FontWeight.Normal),
    Font(R.font.tiktok_sans_semibold, FontWeight.SemiBold),
    Font(R.font.tiktok_sans_extrabold, FontWeight.ExtraBold),
)

@Composable
fun CheckingAgeScreen(
    state: AgeCheckState,
    message: String?,
    isChecking: Boolean,
    onSubmitBirthDate: (String) -> Unit,
    onVerifyIdentity: () -> Unit,
    onContinueReadOnly: () -> Unit,
    progressive: Boolean = false,
    canContinueReadOnly: Boolean = true,
    onLogout: () -> Unit = {},
    onAppeal: (String) -> Unit = {},
    onRetryAgeCheck: () -> Unit = {},
) {
    var birthDate by remember { mutableStateOf("") }
    var appealReason by remember { mutableStateOf("") }
    val needsIdentity = state == AgeCheckState.NEEDS_PLAY_VERIFICATION ||
        state == AgeCheckState.VERIFICATION_REQUIRED
    val description = when (state) {
        AgeCheckState.CHECKING ->
            if (isChecking) "Estamos verificando o estado de idade desta conta."
            else "Não foi possível confirmar o acesso da conta. Confira sua conexão e tente novamente."
        AgeCheckState.NEEDS_BIRTH_DATE ->
            "Informe sua data de nascimento para continuar. Depois de confirmada, ela não poderá ser alterada pelo aplicativo."
        AgeCheckState.NEEDS_PLAY_VERIFICATION,
        AgeCheckState.VERIFICATION_REQUIRED ->
            if (progressive) "Precisamos confirmar sua idade. Algumas ações ficam suspensas até concluir a verificação."
            else "Para usar os recursos sociais, confirme que você tem 18 anos ou mais."
        AgeCheckState.RESTRICTED_UNDER_13 ->
            "Esta conta está na faixa de idade abaixo de 13 anos. Os recursos sociais, de criador, afiliados e financeiros ficam bloqueados."
        AgeCheckState.RESTRICTED_13_17,
        AgeCheckState.RESTRICTED_UNDER_18 ->
            "Esta conta está abaixo de 18 anos. Os recursos sociais, de criador, afiliados e financeiros ficam bloqueados."
        AgeCheckState.NORMAL_ACCESS,
        AgeCheckState.VERIFIED_18_PLUS -> "Você já pode usar os recursos permitidos para sua faixa etária."
    }

    Surface(modifier = Modifier.fillMaxSize(), color = AgeCream) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val mascotSize = if (maxHeight < 640.dp) 128.dp else 164.dp
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = AgeInk)) { append("Afili") }
                        withStyle(SpanStyle(color = AgeOrange)) { append("shop") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 26.sp,
                    fontFamily = AgeFont,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp,
                )
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = AgeBorder.copy(alpha = 0.65f))
                Spacer(Modifier.height(26.dp))
                Box(
                    modifier = Modifier
                        .size(mascotSize + 24.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(AgeOrange.copy(alpha = 0.22f), AgeOrange.copy(alpha = 0f)),
                            ),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = R.drawable.afilishop_age_astronaut,
                        contentDescription = null,
                        modifier = Modifier.size(mascotSize).clip(CircleShape),
                        contentScale = ContentScale.Fit,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    buildAnnotatedString {
                        if (state == AgeCheckState.VERIFIED_18_PLUS) {
                            append("Idade confirmada")
                        } else {
                            append("Confirme sua ")
                            withStyle(
                                SpanStyle(
                                    color = AgeOrange,
                                    shadow = Shadow(
                                        color = AgeOrange.copy(alpha = 0.25f),
                                        offset = Offset(0f, 3f),
                                        blurRadius = 8f,
                                    ),
                                ),
                            ) { append("idade") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = AgeInk,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = AgeFont,
                    fontSize = 32.sp,
                    lineHeight = 39.sp,
                    letterSpacing = (-0.6).sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    description,
                    modifier = Modifier.fillMaxWidth(),
                    color = AgeMuted,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = AgeFont,
                    lineHeight = 24.sp,
                )

                // Keep backend errors and progress visible, without replacing
                // the stable introduction or hiding a failed verification.
                message?.takeIf { it.isNotBlank() && it != description }?.let { notice ->
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AgeBorder),
                    ) {
                        Text(
                            notice,
                            modifier = Modifier.padding(14.dp),
                            color = AgeMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = AgeFont,
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))

                when (state) {
                    AgeCheckState.CHECKING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(vertical = 16.dp),
                            color = AgeOrange,
                        )
                        if (!isChecking) TextButton(onClick = onRetryAgeCheck) { Text("Tentar novamente", fontFamily = AgeFont) }
                    }
                    AgeCheckState.NEEDS_BIRTH_DATE -> {
                        OutlinedTextField(
                            value = birthDate,
                            onValueChange = { raw ->
                                birthDate = formatAgeBirthDateInput(raw)
                            },
                            enabled = !isChecking,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = AgeFont, fontWeight = FontWeight.Normal, color = AgeInk,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AgeInk,
                                unfocusedTextColor = AgeInk,
                                disabledTextColor = AgeInk.copy(alpha = 0.65f),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                disabledContainerColor = Color.White,
                                focusedLabelColor = AgeOrange,
                                unfocusedLabelColor = AgeMuted,
                                focusedPlaceholderColor = AgeMuted,
                                unfocusedPlaceholderColor = AgeMuted,
                                focusedSupportingTextColor = AgeMuted,
                                unfocusedSupportingTextColor = AgeMuted,
                                cursorColor = AgeOrange,
                                focusedBorderColor = AgeOrange,
                                unfocusedBorderColor = AgeBorder,
                            ),
                            label = { Text("Data de nascimento", fontFamily = AgeFont) },
                            placeholder = { Text("15/08/1997", fontFamily = AgeFont) },
                            leadingIcon = {
                                Icon(Icons.Outlined.DateRange, contentDescription = null, tint = AgeOrange)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            supportingText = {
                                Text("Usada somente para segurança e controle de acesso por idade.", fontFamily = AgeFont)
                            },
                        )
                        Spacer(Modifier.height(16.dp))
                        AgePrimaryButton(
                            label = if (isChecking) "Salvando…" else "Continuar",
                            enabled = !isChecking && ageBirthDateForSubmission(birthDate) != null,
                            onClick = {
                                ageBirthDateForSubmission(birthDate)?.let(onSubmitBirthDate)
                            },
                        )
                    }
                    AgeCheckState.NEEDS_PLAY_VERIFICATION,
                    AgeCheckState.VERIFICATION_REQUIRED -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color.White.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, AgeBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                AgeInfoRow(Icons.Outlined.Badge, "Documento e selfie", AgeOrange)
                                AgeInfoRow(Icons.Outlined.VerifiedUser, "Verificação protegida", AgeInk)
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        AgePrimaryButton(
                            label = if (isChecking) "Abrindo verificação…" else "Verificar documento e idade",
                            enabled = !isChecking,
                            onClick = onVerifyIdentity,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (canContinueReadOnly) TextButton(
                            onClick = onContinueReadOnly,
                            enabled = !isChecking,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = AgeOrange),
                        ) {
                            Text("Continuar somente leitura", textAlign = TextAlign.Center, fontFamily = AgeFont)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Você pode verificar quando quiser.",
                            color = AgeMuted,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = AgeFont,
                            textAlign = TextAlign.Center,
                        )
                    }
                    AgeCheckState.RESTRICTED_UNDER_13 -> {
                        Text("O Afilishop exige pelo menos 13 anos. Se houver um erro, solicite uma revisão.", fontFamily = AgeFont)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(value = appealReason, onValueChange = { appealReason = it.take(1000) },
                            label = { Text("Motivo da revisão") }, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = { onAppeal(appealReason) }, enabled = appealReason.trim().length >= 10 && !isChecking) {
                            Text("Solicitar revisão", fontFamily = AgeFont)
                        }
                    }
                    AgeCheckState.RESTRICTED_13_17,
                    AgeCheckState.RESTRICTED_UNDER_18 -> {
                        AgePrimaryButton(
                            label = "Continuar somente leitura",
                            enabled = !isChecking,
                            onClick = onContinueReadOnly,
                        )
                    }
                    AgeCheckState.NORMAL_ACCESS,
                    AgeCheckState.VERIFIED_18_PLUS -> Unit
                }
                TextButton(onClick = onLogout, enabled = !isChecking) { Text("Sair da conta", fontFamily = AgeFont) }
                if (needsIdentity) {
                    Spacer(Modifier.height(30.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = AgeMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Verificação por Didit", color = AgeMuted, style = MaterialTheme.typography.bodySmall, fontFamily = AgeFont)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AgeInfoRow(icon: ImageVector, label: String, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Text(label, color = AgeInk, style = MaterialTheme.typography.bodyMedium, fontFamily = AgeFont, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AgePrimaryButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AgeOrange,
            contentColor = Color.White,
            disabledContainerColor = AgeOrange.copy(alpha = 0.45f),
            disabledContentColor = Color.White,
        ),
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            fontFamily = AgeFont,
            textAlign = TextAlign.Center,
        )
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.padding(start = 10.dp).size(20.dp),
        )
    }
}

