package com.afilishop.app.ui.screens

import android.content.Intent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.afilishop.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.afilishop.app.R
import com.afilishop.app.auth.OAuthDeepLink
import com.afilishop.app.ui.AfiliShopViewModel

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.afilishop.app.auth.authBirthDateInput
import com.afilishop.app.auth.authBirthDateIso
import com.afilishop.app.data.AuthWelcomeStore

enum class AuthMode { LOGIN, SIGN_UP, RECOVER }


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onTerms: () -> Unit,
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
    var mode by rememberSaveable { mutableStateOf(AuthMode.LOGIN) }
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
    val welcomeStore = remember(context) { AuthWelcomeStore(context) }
    val welcomeHistory = remember(welcomeStore) { welcomeStore.read() }
    val returning = welcomeHistory.isReturning(email)
    val title = when (mode) {
        AuthMode.LOGIN -> if (returning) "Bem-vindo de volta" else "Seja bem-vindo"
        AuthMode.SIGN_UP -> "Seja bem-vindo"
        AuthMode.RECOVER -> "Recuperar senha"
    }
    val subtitle = when (mode) {
        AuthMode.LOGIN -> if (returning) "Seus favoritos e criadores, em um só lugar."
            else "Sua próxima descoberta começa aqui."
        AuthMode.SIGN_UP -> "Crie sua conta e descubra o seu universo."
        AuthMode.RECOVER -> "Informe seu e-mail para receber o link de recuperação."
    }
    val authFeedback = state.authMessage ?: oauthLaunchError
    val googleInteraction = remember { MutableInteractionSource() }
    val googlePressed by googleInteraction.collectIsPressedAsState()
    val googleScale by animateFloatAsState(
        if (googlePressed && !state.isLoading) 0.98f else 1f,
        spring(dampingRatio = 0.85f, stiffness = 520f), label = "google-press",
    )
    val primaryInteraction = remember { MutableInteractionSource() }
    val primaryPressed by primaryInteraction.collectIsPressedAsState()
    val primaryScale by animateFloatAsState(
        if (primaryPressed && !state.isLoading) 0.98f else 1f,
        spring(dampingRatio = 0.85f, stiffness = 520f), label = "auth-primary-press",
    )
    val pickerScope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    var offerBrowser by rememberSaveable { mutableStateOf(false) }
    val startGoogle: () -> Unit = {
        if (!choosing && !state.isLoading) {
            choosing = true
            offerBrowser = false
            viewModel.clearMessage()
            oauthLaunchError = null
            pickerScope.launch {
                try {
                    check(BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotEmpty())
                    val nonce = android.util.Base64.encodeToString(
                        java.security.SecureRandom().generateSeed(32),
                        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                    )
                    val challenge = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(nonce.toByteArray(Charsets.UTF_8))
                        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
                    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                        .setNonce(challenge).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                        .filterIsInstance<android.app.Activity>().first()
                    val credential = CredentialManager.create(activity).getCredential(activity, request).credential
                    check(credential is CustomCredential &&
                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    offerBrowser = true
                    viewModel.acceptGoogleCredential(token, nonce)
                } catch (_: GetCredentialCancellationException) {
                    // Closing the system picker must never open the browser automatically.
                    offerBrowser = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    offerBrowser = true
                    oauthLaunchError = "Não foi possível abrir o seletor do Google. Tente novamente ou use o navegador."
                } finally {
                    choosing = false
                }
            }
        }
    }
    val primaryEnabled = !choosing && !state.isLoading && email.contains("@") &&
        (mode == AuthMode.RECOVER || password.length >= 6) &&
        (mode != AuthMode.SIGN_UP || (name.trim().length >= 2 && authBirthDateIso(birthDate) != null))
    val submit: () -> Unit = {
        if (primaryEnabled) {
            viewModel.clearMessage()
            oauthLaunchError = null
            when (mode) {
                AuthMode.LOGIN -> viewModel.signIn(email.trim(), password, onDone)
                AuthMode.SIGN_UP -> viewModel.signUp(
                    email.trim(), password, name.trim(), authBirthDateIso(birthDate).orEmpty(), onDone,
                )
                AuthMode.RECOVER -> viewModel.requestPasswordReset(email.trim())
            }
        }
    }
    val openBrowser: () -> Unit = {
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
    }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    val closeForm = {
        formOpen = false
        passwordVisible = false
        password = ""
        oauthLaunchError = null
        viewModel.clearMessage()
    }
    if (!formOpen) {
        LoginLanding(padding, state.isLoading || choosing, authFeedback, startGoogle, onTerms, if (offerBrowser) openBrowser else null) { target ->
            mode = target
            viewModel.clearMessage()
            oauthLaunchError = null
            formOpen = true
        }
        return
    }
    BackHandler { closeForm() }
    LaunchedEffect(Unit) { entered = true }

    Scaffold(modifier = Modifier.padding(padding), containerColor = Color.Black) { inner ->
        Box(
            Modifier.fillMaxSize().padding(inner).background(Color.Black).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedVisibility(visible = entered, enter = fadeIn(tween(280))) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TextButton(onClick = { closeForm() }, modifier = Modifier.align(Alignment.Start)) {
                        Text("‹  Voltar", color = Color.White)
                    }
                    AuthSpaceHero()
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            title, color = Color.White, fontSize = 27.sp, lineHeight = 33.sp,
                            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            subtitle, color = AuthMuted, fontSize = 14.sp, lineHeight = 21.sp,
                            fontFamily = FontFamily.SansSerif,
                        )
                        Spacer(Modifier.height(2.dp))
                        if (mode != AuthMode.RECOVER) {
                            Button(
                                onClick = startGoogle,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                    .graphicsLayer { scaleX = googleScale; scaleY = googleScale },
                                enabled = !choosing && !state.isLoading,
                                interactionSource = googleInteraction,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFF6F6F6), contentColor = Color(0xFF111111),
                                    disabledContainerColor = Color(0xFF555555), disabledContentColor = Color(0xFFCCCCCC),
                                ),
                            ) {
                                Icon(painterResource(R.drawable.ic_google_g), null,
                                    tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.size(12.dp))
                                Text("Continuar com Google", fontSize = 15.sp,
                                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium)
                            }
                            if (offerBrowser && !state.isLoading && !choosing) {
                                BrowserLoginOption(openBrowser)
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                HorizontalDivider(Modifier.weight(1f), color = AuthBorder)
                                Text("ou use seu e-mail", color = AuthMuted, fontSize = 12.sp)
                                HorizontalDivider(Modifier.weight(1f), color = AuthBorder)
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF121316))
                                .border(1.dp, AuthBorder, RoundedCornerShape(20.dp)),
                        ) {
                            if (mode == AuthMode.SIGN_UP) {
                                AuthFormField(name, { name = it.take(50) }, "Nome", "Como você quer ser chamado?",
                                    Icons.Outlined.Person, KeyboardOptions(imeAction = ImeAction.Next))
                                AuthFieldDivider()
                                AuthFormField(birthDate, { birthDate = authBirthDateInput(it) },
                                    "Data de nascimento", "DD/MM/AAAA", Icons.Outlined.DateRange,
                                    KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                                AuthFieldDivider()
                            }
                            AuthFormField(email, { email = it.take(120) }, "E-mail", "Seu e-mail", Icons.Outlined.Email,
                                KeyboardOptions(keyboardType = KeyboardType.Email,
                                    imeAction = if (mode == AuthMode.RECOVER) ImeAction.Done else ImeAction.Next),
                                onDone = submit)
                            if (mode != AuthMode.RECOVER) {
                                AuthFieldDivider()
                                AuthFormField(password, { password = it.take(128) }, "Senha", "Sua senha",
                                    Icons.Outlined.Lock,
                                    KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                    transformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    onDone = submit,
                                    trailing = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                                                tint = AuthMuted, modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    })
                            }
                        }
                        if (mode == AuthMode.SIGN_UP) {
                            Text("Use pelo menos 6 caracteres na senha.", color = AuthMuted, fontSize = 12.sp)
                        }
                        if (mode == AuthMode.LOGIN) {
                            TextButton(
                                onClick = { mode = AuthMode.RECOVER; viewModel.clearMessage(); oauthLaunchError = null },
                                enabled = !state.isLoading,
                                modifier = Modifier.align(Alignment.End),
                                colors = ButtonDefaults.textButtonColors(contentColor = AuthOrange),
                            ) { Text("Esqueci minha senha", fontSize = 13.sp) }
                        }
                        Button(
                            onClick = submit,
                            enabled = primaryEnabled,
                            interactionSource = primaryInteraction,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent, contentColor = Color.White,
                                disabledContainerColor = Color(0xFF28282A), disabledContentColor = Color(0xFF999999),
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .graphicsLayer { scaleX = primaryScale; scaleY = primaryScale }
                                .clip(RoundedCornerShape(18.dp))
                                .then(if (primaryEnabled) Modifier.background(Brush.verticalGradient(
                                    listOf(Color(0xFFFF851B), AuthOrange))) else Modifier),
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(when (mode) {
                                        AuthMode.LOGIN -> "Entrar"
                                        AuthMode.SIGN_UP -> "Criar conta"
                                        AuthMode.RECOVER -> "Enviar link"
                                    }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.SansSerif)
                                    Icon(Icons.Default.ArrowForward, null, Modifier.align(Alignment.CenterEnd).size(20.dp))
                                }
                            }
                        }
                        AnimatedVisibility(!authFeedback.isNullOrBlank()) {
                            Text(authFeedback.orEmpty(), color = AuthOrange, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center) {
                            Text(if (mode == AuthMode.SIGN_UP) "Já tem uma conta?" else "Ainda não tem conta?",
                                modifier = Modifier.weight(1f, fill = false), textAlign = TextAlign.End,
                                color = AuthMuted, fontSize = 12.sp)
                            TextButton(
                                onClick = {
                                    mode = if (mode == AuthMode.SIGN_UP) AuthMode.LOGIN else AuthMode.SIGN_UP
                                    viewModel.clearMessage(); oauthLaunchError = null
                                },
                                enabled = !state.isLoading,
                                colors = ButtonDefaults.textButtonColors(contentColor = AuthOrange),
                            ) { Text(if (mode == AuthMode.SIGN_UP) "Entrar" else "Criar conta", fontSize = 12.sp) }
                        }
                        if (mode == AuthMode.RECOVER) {
                            TextButton(onClick = { mode = AuthMode.LOGIN; viewModel.clearMessage(); oauthLaunchError = null },
                                enabled = !state.isLoading, modifier = Modifier.align(Alignment.CenterHorizontally),
                                colors = ButtonDefaults.textButtonColors(contentColor = AuthOrange)) {
                                Text("Voltar para o login")
                            }
                        }
                    }
                }
            }
        }
    }
}

private val AuthOrange = Color(0xFFFF6A00)
private val AuthMuted = Color(0xFFB7B7BC)
private val AuthBorder = Color(0xFF343438)

@Composable
private fun AuthSpaceHero() {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val heroHeight = if (compact) 116.dp else maxWidth * (2f / 3f)
        Box(Modifier.fillMaxWidth().height(heroHeight)) {
            // Coil decodes the bundled WebP without painterResource's BitmapDrawable cast.
            AsyncImage(
                model = R.drawable.afilishop_login_hero,
                contentDescription = "Astronauta AfiliShop com cinco dedos e foguete",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("Afili") }
                    withStyle(SpanStyle(color = AuthOrange)) { append("Shop") }
                },
                fontSize = if (compact) 32.sp else 46.sp,
                lineHeight = if (compact) 38.sp else 52.sp,
                fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun AuthFieldDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = AuthBorder.copy(alpha = 0.8f))
}

@Composable
private fun AuthFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    icon: ImageVector,
    options: KeyboardOptions,
    transformation: VisualTransformation = VisualTransformation.None,
    onDone: () -> Unit = {},
    trailing: @Composable (() -> Unit)? = null,
) {
    TextField(
        value = value, onValueChange = onValueChange,
        label = { Text(label, fontFamily = FontFamily.SansSerif) },
        placeholder = { Text(placeholder, fontFamily = FontFamily.SansSerif) },
        leadingIcon = { Icon(icon, null, Modifier.size(22.dp)) },
        trailingIcon = trailing,
        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
        singleLine = true, keyboardOptions = options,
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        visualTransformation = transformation,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
        colors = TextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedLabelColor = AuthOrange, unfocusedLabelColor = AuthMuted,
            focusedPlaceholderColor = AuthMuted, unfocusedPlaceholderColor = AuthMuted,
            focusedLeadingIconColor = AuthMuted, unfocusedLeadingIconColor = AuthMuted,
            focusedIndicatorColor = AuthOrange, unfocusedIndicatorColor = Color.Transparent,
            cursorColor = AuthOrange,
        ),
    )
}

@Composable
private fun LoginLanding(
    padding: PaddingValues,
    busy: Boolean,
    feedback: String?,
    google: () -> Unit,
    terms: () -> Unit,
    browser: (() -> Unit)?,
    open: (AuthMode) -> Unit,
) {
    val context = LocalContext.current
    val logo = remember(context) { context.applicationInfo.loadIcon(context.packageManager) }
    Box(Modifier.fillMaxSize().background(Color(0xFF220C46))) {
        CreatorWall()
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0x59482082), .35f to Color(0x7A27074F),
            .62f to Color(0x9420074F), 1f to Color(0xF018033F)
        )))
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
            contentAlignment = Alignment.TopCenter) {
            val height = maxHeight
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = height), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height((height * .18f).coerceAtMost(180.dp)))
                AsyncImage(model = logo, contentDescription = null,
                    modifier = Modifier.size(68.dp).clip(RoundedCornerShape(17.dp)))
                Spacer(Modifier.height(10.dp))
                Text("AfiliShop", color = Color.White, fontSize = 27.sp,
                    fontWeight = FontWeight.Black, letterSpacing = .4.sp)
                Text("Vídeos, compras e comunidade", color = Color.White,
                    fontSize = 14.sp, fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(1.7f).heightIn(min = 26.dp))
                Column(Modifier.widthIn(max = 310.dp).fillMaxWidth(.79f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LoginPill("Entrar com Google", busy, google) {
                        Icon(painterResource(R.drawable.ic_google_g), null,
                            tint = Color.Unspecified, modifier = Modifier.size(25.dp))
                    }
                    LoginPill("Entrar com e-mail", busy, { open(AuthMode.LOGIN) }) {
                        Icon(Icons.Outlined.Email, null, tint = Color(0xFF682CC1), modifier = Modifier.size(25.dp))
                    }
                }
                if (!busy && browser != null) BrowserLoginOption(browser)
                if (busy) CircularProgressIndicator(Modifier.padding(top = 10.dp).size(22.dp),
                    color = Color.White, strokeWidth = 2.dp)
                if (!feedback.isNullOrBlank()) Text(feedback, color = Color.White,
                    fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp).background(Color(0xAA1C102D), RoundedCornerShape(12.dp))
                        .padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite })
                Spacer(Modifier.height(16.dp))
                TextButton(enabled = !busy, onClick = { open(AuthMode.SIGN_UP) }) {
                    Icon(Icons.Outlined.Person, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Criar conta", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = terms) {
                    Text("Ao entrar, você concorda com os Termos de Uso e a Política de Privacidade.",
                        color = Color(0xFFECE6F8), textAlign = TextAlign.Center, fontSize = 12.sp,
                        lineHeight = 16.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                }
                Spacer(Modifier.weight(.45f).heightIn(min = 14.dp))
            }
        }
    }
}

@Composable
private fun BrowserLoginOption(open: () -> Unit) {
    TextButton(onClick = open) {
        Text("Usar Google pelo navegador", color = Color.White)
    }
}

@Composable
private fun LoginPill(label: String, busy: Boolean, action: () -> Unit, symbol: @Composable () -> Unit) {
    androidx.compose.material3.Button(onClick = action, enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF201D26))) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            symbol()
            Text(label, Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun CreatorWall() {
    val resources = LocalContext.current.resources
    val sheet by produceState<android.graphics.Bitmap?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            android.graphics.BitmapFactory.decodeResource(resources, R.drawable.auth_creators)
        }
    }
    val bitmap = sheet ?: return
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val phase = if (lifecycle.isAtLeast(Lifecycle.State.RESUMED) &&
        android.animation.ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "wall").animateFloat(
            0f, 1f, infiniteRepeatable(tween(36000, easing = LinearEasing)), label = "scroll")
    } else null
    Box(Modifier.fillMaxSize().drawWithCache {
        val cardWidth = maxOf(size.width * .46f, size.height * .195f)
        val gap = cardWidth * .046f
        val step = cardWidth * 1.5f + gap
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val src = android.graphics.Rect()
        val dst = android.graphics.RectF()
        val clip = android.graphics.Path()
        onDrawBehind {
            val canvas = drawContext.canvas.nativeCanvas
            val progress = phase?.value ?: 0f
            val save = canvas.save()
            canvas.rotate(11f, size.width / 2f, size.height / 2f)
            for (column in -2..2) {
                val x = (size.width - cardWidth) / 2f + column * (cardWidth + gap)
                val col = (column + 4) % 3
                val drift = if (col == 1) progress else -progress
                val start = ((drift * 3f + col * .58f) % 3f) * step
                for (row in -6..11) {
                    val y = start + row * step
                    if (y > size.height + size.width * .18f || y + step < -size.width * .18f) continue
                    val index = (row + 6) % 3
                    src.set(col * bitmap.width / 3 + 2, index * bitmap.height / 3 + 2,
                        (col + 1) * bitmap.width / 3 - 2, (index + 1) * bitmap.height / 3 - 2)
                    dst.set(x, y, x + cardWidth, y + step - gap)
                    clip.rewind()
                    clip.addRoundRect(dst, gap, gap, android.graphics.Path.Direction.CW)
                    val tile = canvas.save()
                    canvas.clipPath(clip)
                    canvas.drawBitmap(bitmap, src, dst, paint)
                    canvas.restoreToCount(tile)
                }
            }
            canvas.restoreToCount(save)
        }
    })
}
