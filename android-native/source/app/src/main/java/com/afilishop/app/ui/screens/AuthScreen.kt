package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.auth.OAuthDeepLink
import com.afilishop.app.ui.AfiliShopViewModel

enum class AuthMode { LOGIN, SIGN_UP, RECOVER }

private val AppleEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onDone: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val oauthToolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var oauthLaunchError by remember { mutableStateOf<String?>(null) }
    var pendingOAuthUri by remember { mutableStateOf<Uri?>(null) }
    var triedCustomSchemeAuthTab by remember { mutableStateOf(false) }
    var relaunchWithCustomScheme by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf(false) }
    val oauthLauncher = rememberLauncherForActivityResult(
        contract = AuthTabIntent.AuthenticateUserResultContract(),
    ) { result ->
        val callback = result.resultUri?.toString().orEmpty()
        val parameters = OAuthDeepLink.parameters(callback)
        val accessToken = parameters["access_token"]
        val returnedState = parameters["oauth_state"] ?: parameters["state"]

        when {
            result.resultCode == AuthTabIntent.RESULT_OK &&
                OAuthDeepLink.isGoogleCallback(callback) &&
                !accessToken.isNullOrBlank() -> {
                oauthLaunchError = null
                viewModel.restoreGoogleSession(
                    accessToken = accessToken,
                    refreshToken = parameters["refresh_token"],
                    returnedState = returnedState,
                    onSuccess = onDone,
                )
            }

            result.resultCode == AuthTabIntent.RESULT_VERIFICATION_FAILED ||
                result.resultCode == AuthTabIntent.RESULT_VERIFICATION_TIMED_OUT -> {
                val uri = pendingOAuthUri
                if (uri == null) {
                    oauthLaunchError = "Não foi possível validar o retorno seguro do Google."
                } else {
                    // A prévia pode ainda não ter o certificado publicado no
                    // Digital Asset Links do domínio. Nesse caso observamos o
                    // afilishop:// emitido pela ponte e o Auth Tab continua
                    // fechando sozinho, sem pedir que o usuário aperte Voltar.
                    val openedWithScheme = if (!triedCustomSchemeAuthTab) {
                        triedCustomSchemeAuthTab = true
                        relaunchWithCustomScheme = true
                        true
                    } else false

                    if (!openedWithScheme) {
                        runCatching {
                            CustomTabsIntent.Builder()
                                .setShowTitle(false)
                                .setUrlBarHidingEnabled(true)
                                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                                .setToolbarColor(oauthToolbarColor)
                                .build()
                                .launchUrl(context, uri)
                        }.onFailure {
                            oauthLaunchError = "Não foi possível abrir o Google neste aparelho."
                        }
                    }
                }
            }

            result.resultCode == AuthTabIntent.RESULT_CANCELED -> {
                oauthLaunchError = "Login Google cancelado."
            }

            else -> {
                val message = parameters["error_description"]
                    ?: parameters["error"]
                    ?: "O Google não devolveu uma sessão válida."
                oauthLaunchError = message
                viewModel.reportGoogleAuthError(returnedState, message)
            }
        }
    }
    LaunchedEffect(relaunchWithCustomScheme, pendingOAuthUri) {
        val uri = pendingOAuthUri
        if (!relaunchWithCustomScheme || uri == null) return@LaunchedEffect
        relaunchWithCustomScheme = false
        runCatching {
            AuthTabIntent.Builder()
                .build()
                .launch(oauthLauncher, uri, "afilishop")
        }.onFailure {
            runCatching {
                CustomTabsIntent.Builder()
                    .setShowTitle(false)
                    .setUrlBarHidingEnabled(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                    .setToolbarColor(oauthToolbarColor)
                    .build()
                    .launchUrl(context, uri)
            }.onFailure {
                oauthLaunchError = "Não foi possível abrir o Google neste aparelho."
            }
        }
    }
    val presentation = state.home.presentation
    val brandName = presentation.brandName.ifBlank { "AfiliShop" }
    val brandLogo = presentation.logoUrl?.let(::resolvedAuthAsset)
    val loginBackground = presentation.loginBackgroundUrl?.let(::resolvedAuthAsset)

    val googleInteraction = remember { MutableInteractionSource() }
    val googlePressed by googleInteraction.collectIsPressedAsState()
    val googleScale by animateFloatAsState(
        targetValue = if (googlePressed && !state.isLoading) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "google-press",
    )
    val primaryInteraction = remember { MutableInteractionSource() }
    val primaryPressed by primaryInteraction.collectIsPressedAsState()
    val primaryScale by animateFloatAsState(
        targetValue = if (primaryPressed && !state.isLoading) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "auth-primary-press",
    )

    LaunchedEffect(Unit) { entered = true }

    val title = when (mode) {
        AuthMode.SIGN_UP -> "Criar sua conta"
        AuthMode.RECOVER -> "Recuperar senha"
        AuthMode.LOGIN -> presentation.loginTitle ?: "Bem-vindo de volta"
    }
    val subtitle = when (mode) {
        AuthMode.SIGN_UP -> "Crie seu perfil e faça parte da comunidade AfiliShop."
        AuthMode.RECOVER -> "Informe seu e-mail para receber um link seguro de redefinição."
        AuthMode.LOGIN -> presentation.loginSubtitle
            ?: "Entre para salvar favoritos, seguir criadores e acessar sua área VIP."
    }

    val authFeedback = state.authMessage ?: oauthLaunchError

    var showEmailSheet by remember { mutableStateOf(false) }
    val launchGoogle: () -> Unit = {
                                    viewModel.clearMessage()
                                    oauthLaunchError = null
                                    val oauthUrl = viewModel.googleOAuthUrl()
                                    if (oauthUrl.isNullOrBlank()) {
                                        oauthLaunchError = "O login Google não está disponível agora."
                                    } else {
                                        val uri = Uri.parse(oauthUrl)
                                        pendingOAuthUri = uri
                                        triedCustomSchemeAuthTab = false
                                        val opened = runCatching {
                                            val authTab = AuthTabIntent.Builder().build()
                                            if (BuildConfig.APPLICATION_ID.endsWith(".debug")) {
                                                // A prévia usa o esquema nativo observado pelo Auth
                                                // Tab e não depende do certificado final da Play.
                                                triedCustomSchemeAuthTab = true
                                                authTab.launch(oauthLauncher, uri, "afilishop")
                                            } else {
                                                // A versão Play observa o callback HTTPS verificado,
                                                // fecha o Google e entrega a sessão sem botão Voltar.
                                                authTab.launch(
                                                    oauthLauncher,
                                                    uri,
                                                    OAuthDeepLink.HTTPS_CALLBACK_HOST,
                                                    OAuthDeepLink.HTTPS_CALLBACK_PATH,
                                                )
                                            }
                                        }.isSuccess
                                        if (!opened) {
                                            runCatching {
                                                CustomTabsIntent.Builder()
                                                    .setShowTitle(false)
                                                    .setUrlBarHidingEnabled(true)
                                                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                                                    .setToolbarColor(oauthToolbarColor)
                                                    .build()
                                                    .launchUrl(context, uri)
                                            }.recoverCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                            }.onFailure {
                                                oauthLaunchError = "Não foi possível abrir o Google neste aparelho."
                                            }
                                        }
                                    }
    }
    val violetDeep = Color(0xFF1A0B3D)
    val violet = Color(0xFF4C1D95)
    val tileColors = listOf(
        Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFF2563EB), Color(0xFFF59E0B),
        Color(0xFF10B981), Color(0xFF9333EA), Color(0xFFEF4444), Color(0xFF0EA5E9),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(violetDeep),
    ) {
        // Capa em mosaico inclinado (estilo do vídeo de referência)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = -8f; scaleX = 1.35f; scaleY = 1.35f },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(7) { row ->
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    repeat(4) { col ->
                        val c = tileColors[(row * 3 + col) % tileColors.size]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(150.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.45f)))),
                        ) {
                            if (!loginBackground.isNullOrBlank()) {
                                AsyncImage(
                                    model = loginBackground,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.85f,
                                )
                            }
                        }
                    }
                }
            }
        }
        // Véu roxo com vinheta
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            violetDeep.copy(alpha = 0.55f),
                            violet.copy(alpha = 0.72f),
                            violetDeep.copy(alpha = 0.97f),
                        ),
                    ),
                ),
        )

        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(420, easing = AppleEaseOut)) +
                slideInVertically(tween(650, easing = AppleEaseOut)) { it / 12 },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .background(
                            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!brandLogo.isNullOrBlank()) {
                        AsyncImage(
                            model = brandLogo,
                            contentDescription = "Logo $brandName",
                            modifier = Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .background(Color(0xFF7C3AED), RoundedCornerShape(22.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("A", color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
                        }
                    }
                }
                Text(
                    brandName.uppercase(),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    presentation.loginSubtitle ?: "A diversão e as compras ao vivo",
                    style = MaterialTheme.typography.titleMedium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.weight(1.3f))

                Button(
                    onClick = launchGoogle,
                    enabled = !state.isLoading,
                    interactionSource = googleInteraction,
                    shape = CircleShape,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF1F1F1F),
                        disabledContainerColor = Color.White.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .graphicsLayer { scaleX = googleScale; scaleY = googleScale },
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = violet)
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_google_g),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.size(12.dp))
                        Text("Login via Google", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    }
                }

                Spacer(Modifier.height(18.dp))
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { mode = AuthMode.LOGIN; viewModel.clearMessage(); showEmailSheet = true },
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape),
                    ) {
                        Icon(Icons.Default.Email, contentDescription = "Entrar com e-mail", tint = Color.White)
                    }
                    IconButton(
                        onClick = { mode = AuthMode.SIGN_UP; viewModel.clearMessage(); showEmailSheet = true },
                        modifier = Modifier
                            .size(54.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape),
                    ) {
                        Icon(Icons.Default.Person, contentDescription = "Criar conta", tint = Color.White)
                    }
                }

                AnimatedVisibility(visible = !authFeedback.isNullOrBlank() && !showEmailSheet) {
                    Text(
                        authFeedback.orEmpty(),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    "Ao fazer login, você concorda com os Termos de Uso e a Política de Privacidade",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    if (showEmailSheet) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showEmailSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (mode == AuthMode.SIGN_UP) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it.take(50) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Nome") },
                                leadingIcon = { Icon(Icons.Default.Person, null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it.take(120) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("E-mail") },
                            leadingIcon = { Icon(Icons.Default.Email, null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = if (mode == AuthMode.RECOVER) ImeAction.Done else ImeAction.Next,
                            ),
                        )

                        if (mode != AuthMode.RECOVER) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it.take(128) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Senha") },
                                leadingIcon = { Icon(Icons.Default.Lock, null) },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                ),
                                supportingText = if (mode == AuthMode.SIGN_UP) {
                                    { Text("Use pelo menos 6 caracteres.") }
                                } else null,
                            )
                        }

                        Button(
                            onClick = {
                                viewModel.clearMessage()
                                when (mode) {
                                    AuthMode.SIGN_UP -> viewModel.signUp(email.trim(), password, name.trim(), onDone)
                                    AuthMode.RECOVER -> viewModel.requestPasswordReset(email.trim())
                                    AuthMode.LOGIN -> viewModel.signIn(email.trim(), password, onDone)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = primaryScale
                                    scaleY = primaryScale
                                },
                            enabled = !state.isLoading &&
                                email.contains("@") &&
                                (mode == AuthMode.RECOVER || password.length >= 6) &&
                                (mode != AuthMode.SIGN_UP || name.trim().length >= 2),
                            interactionSource = primaryInteraction,
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(
                                    when (mode) {
                                        AuthMode.SIGN_UP -> "Criar conta"
                                        AuthMode.RECOVER -> "Enviar link"
                                        AuthMode.LOGIN -> "Entrar"
                                    },
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = !authFeedback.isNullOrBlank(),
                            enter = fadeIn(tween(220, easing = AppleEaseOut)) + expandVertically(),
                            exit = fadeOut(tween(160)) + shrinkVertically(),
                        ) {
                            Text(
                                authFeedback.orEmpty(),
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (mode == AuthMode.LOGIN) {
                            TextButton(
                                onClick = {
                                    mode = AuthMode.RECOVER
                                    viewModel.clearMessage()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) { Text("Esqueci minha senha") }
                        }

                        TextButton(
                            onClick = {
                                mode = if (mode == AuthMode.SIGN_UP) AuthMode.LOGIN else AuthMode.SIGN_UP
                                viewModel.clearMessage()
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(if (mode == AuthMode.SIGN_UP) "Já tenho uma conta" else "Ainda não tenho uma conta")
                        }

                        if (mode == AuthMode.RECOVER) {
                            TextButton(
                                onClick = {
                                    mode = AuthMode.LOGIN
                                    viewModel.clearMessage()
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) { Text("Voltar para o login") }
                        }
            }
        }
    }
}

private fun resolvedAuthAsset(value: String): String = when {
    value.startsWith("http://") || value.startsWith("https://") -> value
    value.startsWith("/") -> BuildConfig.API_BASE_URL.trimEnd('/') + value
    else -> value
}
