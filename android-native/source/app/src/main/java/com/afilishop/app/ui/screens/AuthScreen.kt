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
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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

    // Never ask Google again while the encrypted local session is still being
    // restored. If restoration succeeds after a private-route navigation raced
    // with startup, leave auth immediately without opening an OAuth surface.
    LaunchedEffect(state.isSessionRestoring, state.user?.id) {
        if (!state.isSessionRestoring && state.user != null) onDone()
    }
    if (state.isSessionRestoring) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val context = LocalContext.current
    val oauthToolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var name by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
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
    val brandName = "AfiliShop"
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

    Scaffold(modifier = Modifier.padding(padding)) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (!loginBackground.isNullOrBlank()) {
                AsyncImage(
                    model = loginBackground,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.52f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.9f),
                                    MaterialTheme.colorScheme.background,
                                ),
                            ),
                        ),
                )
            }
            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(420, easing = AppleEaseOut)) +
                    slideInVertically(tween(650, easing = AppleEaseOut)) { it / 12 } +
                    scaleIn(tween(650, easing = AppleEaseOut), initialScale = 0.97f),
            ) {
                Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                Box(
                    modifier = Modifier.size(112.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                        Color.Transparent,
                                    ),
                                ),
                                CircleShape,
                            ),
                    )
                    Image(
                        painter = painterResource(R.drawable.afilishop_login_astronaut),
                        contentDescription = "Astronauta AfiliShop",
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }
                Text(
                    brandName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp),
                )

                Spacer(Modifier.height(24.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (mode != AuthMode.RECOVER) {
                            Button(
                                onClick = {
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
                                            // O broker Lovable abre o seletor do Google. A ponte
                                            // devolve a sessão ao esquema nativo do aplicativo.
                                            triedCustomSchemeAuthTab = true
                                            AuthTabIntent.Builder()
                                                .build()
                                                .launch(oauthLauncher, uri, "afilishop")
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
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = googleScale
                                        scaleY = googleScale
                                    },
                                enabled = !state.isLoading,
                                interactionSource = googleInteraction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFF641E),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_google_g),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.size(10.dp))
                                Text("Continuar com Google", fontWeight = FontWeight.Bold)
                            }

                            Text(
                                "ou entre com e-mail",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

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
                                leadingIcon = { Icon(Icons.Default.DateRange, null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                ),
                                supportingText = {
                                    Text("A data é usada apenas para segurança e controle de acesso por idade.")
                                },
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
                                    AuthMode.SIGN_UP -> viewModel.signUp(
                                        email.trim(),
                                        password,
                                        name.trim(),
                                        birthDate,
                                        onDone,
                                    )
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
                                (mode != AuthMode.SIGN_UP || (
                                    name.trim().length >= 2 &&
                                        Regex("\\d{4}-\\d{2}-\\d{2}").matches(birthDate)
                                )),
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

                Text(
                    "Sua sessão é mantida com segurança no dispositivo.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp),
                )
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
