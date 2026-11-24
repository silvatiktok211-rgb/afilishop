package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onLogin: () -> Unit,
    onProfile: () -> Unit,
    onCreatorAnalytics: () -> Unit,
    onCompanyAnalytics: () -> Unit,
    onBoost: () -> Unit,
    onNotifications: () -> Unit,
    onCommunity: () -> Unit,
    onLives: () -> Unit,
    onAdmin: () -> Unit,
    onFavorites: () -> Unit,
    onPoints: () -> Unit,
    onSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            viewModel.loadAccountData()
            state.user?.id?.let(viewModel::loadSocialProfile)
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Conta e painéis", fontWeight = FontWeight.Bold) },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.user == null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "A AfiliShop se adapta ao seu jeito de usar",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Entre para comprar, salvar ofertas, criar conteúdo ou acompanhar sua área profissional sem misturar tudo na mesma tela.",
                            modifier = Modifier.padding(top = 7.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onLogin,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        ) {
                            Text("Entrar ou criar conta", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                return@Column
            }

            val creatorVideos = state.profileVideos
            val professionalProducts = state.profileProducts
            val totalViews = creatorVideos.sumOf { it.viewsCount }
            val totalLikes = creatorVideos.sumOf { it.likesCount ?: 0 }
            val totalComments = creatorVideos.sumOf { it.commentsCount ?: 0 }
            val engagement = if (totalViews > 0) {
                ((totalLikes + totalComments).toDouble() / totalViews.toDouble()) * 100.0
            } else 0.0
            val ownedStore = state.store?.takeIf { it.ownerId == state.user?.id }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!state.profile?.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = state.profile?.avatarUrl,
                                    contentDescription = state.profile?.displayName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Text(
                                    (state.profile?.displayName ?: state.user?.email ?: "A")
                                        .take(1)
                                        .uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f).padding(start = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        Icons.Default.PersonOutline,
                                        null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        "Conta pessoal",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                            }
                            Text(
                                state.profile?.displayName ?: "Usuário AfiliShop",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            state.user?.email?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val subscription = state.subscription
                            if (subscription?.status == "active") {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFFFF1E6),
                                    modifier = Modifier.padding(top = 4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.WorkspacePremium,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            "VIP ativo • ${subscription.slotsTotal ?: 0} buscas/dia",
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(start = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        AccountMetric("Favoritos", state.favoriteIds.size.toString())
                        AccountMetric("Pontos", (state.points?.balance ?: 0).toString())
                        AccountMetric(
                            "Plano",
                            if (state.subscription?.status == "active") "VIP" else "Free",
                        )
                    }

                    OutlinedButton(
                        onClick = onProfile,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    ) {
                        Text("Ver meu perfil", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SectionTitle(
                title = "Espaço do criador",
                subtitle = "Alcance e interação dos seus conteúdos",
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CreatorMetric(
                            icon = Icons.Default.VideoLibrary,
                            label = "Vídeos",
                            value = creatorVideos.size.toString(),
                        )
                        CreatorMetric(
                            icon = Icons.Default.Visibility,
                            label = "Visualizações",
                            value = compactNumber(totalViews),
                        )
                        CreatorMetric(
                            icon = Icons.Default.FavoriteBorder,
                            label = "Curtidas",
                            value = compactNumber(totalLikes),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                "Engajamento estimado",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                String.format(Locale.US, "%.1f%%", engagement),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    Text(
                        if (creatorVideos.isEmpty()) {
                            "Publique seu primeiro vídeo para começar a acompanhar alcance e interação."
                        } else {
                            "Este painel mostra apenas sua atividade como criador; compras, favoritos e pontos ficam separados abaixo."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Button(
                        onClick = onCreatorAnalytics,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.TrendingUp, null, modifier = Modifier.size(19.dp))
                        Text(
                            "Abrir Analytics do criador",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

                        OutlinedButton(
                onClick = onBoost,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Default.RocketLaunch, null, modifier = Modifier.size(19.dp))
                Text("Impulsionar um vídeo", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
            }
SectionTitle(
                title = "Área profissional / Empresa",
                subtitle = "Conteúdo comercial e catálogo sem misturar com sua conta pessoal",
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.48f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (ownedStore != null) Icons.Default.Storefront else Icons.Default.BusinessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                ownedStore?.name ?: "Seu espaço profissional",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (ownedStore?.isVerified == true) {
                                    "Empresa verificada na AfiliShop"
                                } else {
                                    "Use esta área para entender seu lado comercial sem confundir com o perfil pessoal."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ProfessionalMetric(
                            Icons.Default.Inventory2,
                            "Produtos",
                            professionalProducts.size.toString(),
                        )
                        ProfessionalMetric(
                            Icons.Default.VideoLibrary,
                            "Conteúdos",
                            creatorVideos.size.toString(),
                        )
                        ProfessionalMetric(
                            Icons.Default.Visibility,
                            "Alcance",
                            compactNumber(totalViews),
                        )
                    }

                    Text(
                        if (professionalProducts.isEmpty() && ownedStore == null) {
                            "Quando você vincular produtos ou uma loja ao seu perfil, os indicadores profissionais aparecem aqui automaticamente."
                        } else {
                            "Produtos vinculados, conteúdo e alcance ficam agrupados aqui para facilitar a leitura de quem usa a AfiliShop como negócio."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onCompanyAnalytics,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.BusinessCenter, null)
                        Text(
                            "Abrir painel da empresa",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }

                                        OutlinedButton(
                        onClick = onBoost,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.RocketLaunch, null)
                        Text("Criar campanha patrocinada", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
                    }
OutlinedButton(
                        onClick = onProfile,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Storefront, null)
                        Text("Ver vitrine e perfil", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            SectionTitle(
                title = "Sua experiência pessoal",
                subtitle = "Compras, comunidade e configurações",
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column {
                    AccountMenuItem("Favoritos e vídeos salvos", Icons.Default.FavoriteBorder, onFavorites)
                    AccountMenuItem("Pontos e ranking", Icons.Default.StarOutline, onPoints)
                    AccountMenuItem("Notificações", Icons.Default.NotificationsNone, onNotifications)
                    AccountMenuItem("Comunidade e mensagens", Icons.Default.ChatBubbleOutline, onCommunity)
                    AccountMenuItem("Lives", Icons.Default.LiveTv, onLives)
                    AccountMenuItem(
                        title = "Configurações e privacidade",
                        icon = Icons.Default.Settings,
                        onClick = onSettings,
                        subtitle = "Conta, privacidade, notificações e segurança",
                    )
                    if (state.isAdmin) {
                        AccountMenuItem(
                            "Painel administrativo",
                            Icons.Default.AdminPanelSettings,
                            onAdmin,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(
        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CreatorMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(value, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfessionalMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(value, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountMenuItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = subtitle?.let { text -> { Text(text) } },
        leadingContent = {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

private fun compactNumber(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
