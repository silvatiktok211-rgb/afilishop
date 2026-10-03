package com.afilishop.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale

private enum class ProfileTab { VIDEOS, PRODUCTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onUpload: () -> Unit,
    onVideo: (userId: String, videoId: String) -> Unit,
    onProduct: (String) -> Unit,
    onWallet: (() -> Unit)? = null,
    onAnalytics: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    publicUserId: String? = null,
    startEditing: Boolean = false,
    showBack: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isOwn = publicUserId == null || publicUserId == state.user?.id
    val profileUserId = publicUserId ?: state.user?.id
    val profile = state.socialProfile ?: if (isOwn) state.profile else null
    var editing by rememberSaveable(profileUserId) { mutableStateOf(startEditing) }
    var displayName by remember(profileUserId, profile?.displayName) {
        mutableStateOf(profile?.displayName.orEmpty())
    }
    var bio by remember(profileUserId, profile?.bio) {
        mutableStateOf(profile?.bio.orEmpty())
    }
    var selectedTab by rememberSaveable(profileUserId) { mutableStateOf(ProfileTab.VIDEOS) }
    var showProductActionDialog by rememberSaveable(profileUserId) { mutableStateOf(false) }
    var showFrames by rememberSaveable(profileUserId) { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val priceFormatter = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }

    LaunchedEffect(profileUserId) {
        profileUserId?.let(viewModel::loadSocialProfile)
    }
    LaunchedEffect(isOwn, state.user?.id) {
        if (isOwn && state.user != null) viewModel.loadAccountData()
    }
    LaunchedEffect(startEditing) {
        if (startEditing) editing = true
    }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.uploadProfileAvatar(
                uri,
                context.contentResolver.getType(uri) ?: "image/jpeg",
            )
        }
    }

    val shownName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: state.user?.email?.substringBefore('@')
        ?: "Criador AfiliShop"
    val handle = profile?.username?.takeIf { it.isNotBlank() } ?: usernameFrom(shownName)
    val profileVideos = state.profileVideos
    val profileProducts = state.profileProducts
    val totalLikes = profileVideos.sumOf { it.likesCount ?: 0 }
    val verificationType = profile?.verificationType
    val tier = if (isOwn) state.effectiveTier else 0
    val tierLabel = when {
        tier >= 3 -> "VIP"
        tier >= 2 -> "PRO"
        tier >= 1 -> "VERIFICADO"
        else -> "FREE"
    }

    fun shareProfile() {
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/perfil/${profileUserId.orEmpty()}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Perfil no AfiliShop")
            putExtra(Intent.EXTRA_TEXT, "Confira @$handle na AfiliShop: $url")
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar perfil"))
    }

    if (showFrames && isOwn && profileUserId != null) {
        ProfileFramePicker(
            userId = profileUserId,
            avatarUrl = profile?.avatarUrl,
            isAdmin = state.isAdmin,
            onDismiss = { showFrames = false },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("@$handle", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, "Voltar")
                        }
                    }
                },
                actions = {
                    if (isOwn) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, "Menu do perfil")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Moldura de perfil") },
                                    leadingIcon = { Icon(Icons.Default.WorkspacePremium, null) },
                                    onClick = {
                                        menuExpanded = false
                                        showFrames = true
                                    },
                                )
                                onWallet?.let { action ->
                                    DropdownMenuItem(
                                        text = { Text("Carteira") },
                                        leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, null) },
                                        onClick = {
                                            menuExpanded = false
                                            action()
                                        },
                                    )
                                }
                                onAnalytics?.let { action ->
                                    DropdownMenuItem(
                                        text = { Text("Analytics") },
                                        leadingIcon = { Icon(Icons.Default.Analytics, null) },
                                        onClick = {
                                            menuExpanded = false
                                            action()
                                        },
                                    )
                                }
                                onSettings?.let { action ->
                                    DropdownMenuItem(
                                        text = { Text("Configurações") },
                                        leadingIcon = { Icon(Icons.Default.Settings, null) },
                                        onClick = {
                                            menuExpanded = false
                                            action()
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ProfileFrameAvatar(
                            userId = profileUserId,
                            avatarUrl = profile?.avatarUrl,
                            displayName = profile?.displayName,
                            modifier = Modifier.size(104.dp),
                        )
                        if (isOwn && editing) {
                            IconButton(
                                onClick = {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                enabled = !state.isUploading,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(Icons.Default.PhotoCamera, "Trocar foto", tint = Color.White)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            shownName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        if (verificationType != null && verificationType != "none") {
                            Icon(
                                Icons.Default.Verified,
                                "Perfil verificado",
                                tint = Color(0xFF1687FF),
                                modifier = Modifier.padding(start = 5.dp).size(20.dp),
                            )
                        }
                    }
                    Text("@$handle", color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (isOwn) {
                        Row(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tierLabel,
                                color = if (tier >= 2) Color.White else Color(0xFFFF6A00),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (tier >= 2) Color(0xFF111827) else Color(0xFFFFF1E6))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                            if (tier >= 3) {
                                Icon(Icons.Default.Star, "VIP", tint = Color(0xFFFFB000), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (!profile?.bio.isNullOrBlank() || isOwn) {
                        Text(
                            profile?.bio?.takeIf { it.isNotBlank() }
                                ?: "Adicione uma bio para contar quem você é.",
                            textAlign = TextAlign.Center,
                            color = if (profile?.bio.isNullOrBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(top = 18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ProfileMetric("Seguindo", formatMetric(profile?.followingCount ?: 0))
                        ProfileMetric("Seguidores", formatMetric(profile?.followersCount ?: 0))
                        ProfileMetric("Curtidas", formatMetric(totalLikes))
                    }

                    if (isOwn) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = { editing = !editing },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Edit, null)
                                Text(
                                    if (editing) "Fechar edição" else "Editar perfil",
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            OutlinedButton(
                                onClick = ::shareProfile,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Share, null)
                                Text("Compartilhar", modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    } else if (state.user != null && publicUserId != null) {
                        Button(
                            onClick = { viewModel.toggleFollow(publicUserId) },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        ) {
                            Text(if (state.isFollowingPublicProfile) "Deixar de seguir" else "Seguir")
                        }
                    }

                    if (isOwn && editing) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        ) {
                            Column(
                                Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("Editar perfil", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Toque na câmera da foto para escolher uma imagem.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { showFrames = true }) {
                                    Icon(
                                        Icons.Default.WorkspacePremium,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        "Escolher moldura",
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it.take(50) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Nome de exibição") },
                                    singleLine = true,
                                )
                                OutlinedTextField(
                                    value = bio,
                                    onValueChange = { bio = it.take(160) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Bio") },
                                    supportingText = { Text("${bio.length}/160") },
                                    maxLines = 4,
                                )
                                Button(
                                    onClick = {
                                        viewModel.updateProfile(displayName.trim(), bio.trim())
                                        editing = false
                                    },
                                    enabled = displayName.trim().length >= 2 && !state.isUploading,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (state.isUploading) "Enviando foto…" else "Salvar alterações")
                                }
                                state.accountMessage?.let {
                                    Text(it, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    ProfileTabButton(
                        selected = selectedTab == ProfileTab.VIDEOS,
                        label = "Vídeos",
                        count = profileVideos.size,
                        icon = Icons.Default.GridView,
                        modifier = Modifier.weight(1f),
                        onClick = { selectedTab = ProfileTab.VIDEOS },
                    )
                    ProfileTabButton(
                        selected = selectedTab == ProfileTab.PRODUCTS,
                        label = "Produtos",
                        count = profileProducts.size,
                        icon = Icons.Default.ShoppingBag,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isOwn) {
                                showProductActionDialog = true
                            } else {
                                selectedTab = ProfileTab.PRODUCTS
                            }
                        },
                    )
                }
            }

            val selectedContentIsEmpty = when (selectedTab) {
                ProfileTab.VIDEOS -> profileVideos.isEmpty()
                ProfileTab.PRODUCTS -> profileProducts.isEmpty()
            }
            if (state.isProfileLoading && selectedContentIsEmpty) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Carregando perfil…",
                        modifier = Modifier.fillMaxWidth().padding(30.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (selectedTab == ProfileTab.VIDEOS) {
                if (profileVideos.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyProfileSection(
                            text = if (isOwn) "Seu perfil ainda não tem vídeos publicados."
                            else "Este perfil ainda não publicou vídeos.",
                            actionLabel = if (isOwn) "Publicar primeiro vídeo" else null,
                            onAction = onUpload,
                        )
                    }
                } else {
                    items(
                        items = profileVideos,
                        key = { "video-${it.id}" },
                        span = { GridItemSpan(2) },
                    ) { video ->
                        ProfileVideoCard(video) {
                            profileUserId?.let { onVideo(it, video.id) }
                        }
                    }
                }
            } else if (profileProducts.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyProfileSection(
                        text = "Nenhum produto publicado neste perfil.",
                        actionLabel = null,
                        onAction = {},
                    )
                }
            } else {
                items(
                    items = profileProducts,
                    key = { "product-${it.id}" },
                    span = { GridItemSpan(3) },
                ) { product ->
                    ProfileProductCard(product, priceFormatter) {
                        onProduct(product.id)
                    }
                }
            }
        }
    }

    if (showProductActionDialog) {
        AlertDialog(
            onDismissRequest = { showProductActionDialog = false },
            title = { Text("O que deseja fazer?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showProductActionDialog = false
                            selectedTab = ProfileTab.PRODUCTS
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Ver Produtos")
                    }
                    OutlinedButton(
                        onClick = {
                            showProductActionDialog = false
                            onUpload()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Criar Vídeo")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showProductActionDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun ProfileTabButton(
    selected: Boolean,
    label: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "$label $count",
                modifier = Modifier.padding(start = 7.dp),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Box(
            Modifier
                .padding(top = 9.dp)
                .height(2.dp)
                .fillMaxWidth(0.42f)
                .background(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent),
        )
    }
}

@Composable
private fun ProfileVideoCard(video: SocialVideo, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().aspectRatio(9f / 14f),
        shape = RoundedCornerShape(2.dp),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = video.thumbnailUrl ?: video.videoUrl,
                contentDescription = video.caption ?: "Vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(15.dp))
                Text(
                    formatMetric(video.viewsCount),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun ProfileProductCard(product: Product, priceFormatter: NumberFormat, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = product.imageUrl ?: product.images.firstOrNull(),
                    contentDescription = product.title,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            Text(
                product.title,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 9.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            product.price?.let {
                Text(
                    priceFormatter.format(it),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyProfileSection(text: String, actionLabel: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Button(onClick = onAction, modifier = Modifier.padding(top = 12.dp)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun ProfileMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun usernameFrom(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9._]"), "")
        .take(24)
    return normalized.ifBlank { "afilishop" }
}

private fun formatMetric(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
