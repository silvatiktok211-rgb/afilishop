package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.model.NotificationItem
import com.afilishop.app.notifications.notificationDestination
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.PushRegistrationCard
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProduct: (String) -> Unit = {},
    onConversation: (String) -> Unit = {},
    onNavigate: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val notifications = state.notifications
    val loading = state.isLoading && notifications.isEmpty()

    LaunchedEffect(state.user?.id) {
        if (state.user != null) viewModel.refreshNotifications()
    }

    val unreadCount = notifications.count { !it.isRead }

    fun openNotification(notification: NotificationItem) {
        notification.productId?.takeIf { it.isNotBlank() }?.let {
            onProduct(it)
            return
        }

        val link = notification.link.orEmpty()
        if (notification.type == "new_message" && link.startsWith("/mensagens/")) {
            val conversationId = link.removePrefix("/mensagens/").substringBefore('?').trim('/')
            if (conversationId.isNotBlank()) onConversation(conversationId)
            return
        }

        notificationDestination(link)?.let { route ->
            if (route.startsWith("conversation/")) {
                onConversation(route.removePrefix("conversation/"))
            } else {
                onNavigate(route)
            }
            return
        }

        if (link.startsWith("http://") || link.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
            }
            return
        }

        // Compatibilidade com avisos antigos de ativação que foram salvos sem link.
        if (notification.type == "admin" && notification.title.contains("plano", ignoreCase = true)) {
            onNavigate("vip")
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Notificações", fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (unreadCount > 0) {
                                "$unreadCount ${if (unreadCount == 1) "nova" else "novas"}"
                            } else {
                                "Tudo em dia"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unreadCount > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
                actions = {
                    if (unreadCount > 0) {
                        TextButton(onClick = viewModel::markAllNotificationsRead) {
                            Icon(Icons.Default.DoneAll, null, modifier = Modifier.size(18.dp))
                            Text("Ler todas", modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                },
            )
        },
    ) { inner ->
        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentAlignment = Alignment.TopCenter,
            ) {
                CircularProgressIndicator(Modifier.padding(top = 44.dp))
            }

            notifications.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 36.dp),
                ) {
                    Icon(
                        Icons.Default.NotificationsNone,
                        null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        modifier = Modifier.size(46.dp),
                    )
                    Text("Nenhuma notificação por aqui ainda.")
                    PushRegistrationCard()
                }
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                item(key = "native-push-status") {
                    PushRegistrationCard()
                }
                items(notifications, key = { it.id }) { notification ->
                    NotificationCard(
                        notification = notification,
                        onOpen = {
                            if (!notification.isRead) viewModel.markNotificationRead(notification.id)
                            openNotification(notification)
                        },
                        onDelete = {
                            viewModel.deleteNotification(notification.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(
    notification: NotificationItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val unread = !notification.isRead
    val icon = notificationIcon(notification.type)
    val actionLabel = notificationActionLabel(notification)
    val actionable = actionLabel != null

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (actionable) Modifier.clickable(onClick = onOpen) else Modifier),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (unread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (unread) 1.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (unread) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (unread) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
            }

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        notification.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        notificationTimeAgo(notification.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                notification.body?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (unread) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                )
                                Text(
                                    "Nova",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 5.dp),
                                )
                            }
                        }
                    }

                    Box(Modifier.weight(1f))

                    if (actionLabel != null) {
                        TextButton(
                            onClick = onOpen,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(actionLabel, fontWeight = FontWeight.Bold)
                            Icon(
                                Icons.Default.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.padding(start = 4.dp).size(16.dp),
                            )
                        }
                    }
                }
            }

            if (!notification.isSystemProtected) {
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        "Apagar notificação",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

private fun notificationActionLabel(notification: NotificationItem): String? {
    val hasTarget = !notification.productId.isNullOrBlank() || !notification.link.isNullOrBlank()
    return when (notification.type) {
        "new_message" -> if (hasTarget) "Abrir conversa" else null
        "video_like", "video_comment", "video_reply", "video_save" -> if (hasTarget) "Ver vídeo" else null
        "live_started" -> if (hasTarget) "Assistir" else null
        "promo", "favorite_discount", "price_drop", "price_reduction" -> if (hasTarget) "Ver produto" else null
        "follow" -> if (hasTarget) "Ver perfil" else null
        "admin" -> when {
            hasTarget -> "Ver detalhes"
            notification.title.contains("plano", ignoreCase = true) -> "Ver plano"
            else -> null
        }
        else -> if (hasTarget) "Ver" else null
    }
}

private fun notificationIcon(type: String?): ImageVector = when (type) {
    "promo", "favorite_discount" -> Icons.Default.LocalOffer
    "price_drop", "price_reduction" -> Icons.Default.TrendingDown
    "follow" -> Icons.Default.PersonAdd
    "video_like" -> Icons.Default.Favorite
    "video_save" -> Icons.Default.Bookmark
    "video_comment", "video_reply", "new_message" -> Icons.Default.ChatBubbleOutline
    "live_started" -> Icons.Default.Radio
    else -> Icons.Default.NotificationsNone
}

private fun notificationTimeAgo(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(value).toInstant()
        val minutes = ChronoUnit.MINUTES.between(instant, Instant.now()).coerceAtLeast(0)
        when {
            minutes < 1 -> "agora"
            minutes < 60 -> "${minutes} min"
            minutes < 1_440 -> "${minutes / 60} h"
            else -> "${minutes / 1_440} d"
        }
    }.getOrDefault("")
}
