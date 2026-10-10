package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomOutMap
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val SheetBackground = Color(0xFF191C21)
private val SheetCard = Color(0xFF292929)
private val SheetMuted = Color(0xFFB8B8B8)
private val BrandOrange = Color(0xFFFF6A00)

/**
 * Menu de pressão longa do feed. Não existe ação de download por decisão de produto.
 * As ações que dependem do player são entregues por callbacks para manter esta UI
 * desacoplada da reprodução e do backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoFeedActionsSheet(
    isOwner: Boolean,
    speed: Float,
    cleanScreen: Boolean,
    autoScrollEnabled: Boolean,
    backgroundAudioEnabled: Boolean,
    captionsAvailable: Boolean,
    captionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onPromote: () -> Unit,
    onDelete: () -> Unit,
    onNotInterested: () -> Unit,
    onReport: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onCleanScreenChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onCaptionsClick: () -> Unit,
    onPictureInPicture: () -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onWhyThisPost: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetBackground,
        contentColor = Color.White,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp).size(width = 42.dp, height = 4.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF6D6D6D),
            ) {}
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SheetCard),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    if (isOwner) {
                        ActionRow(
                            icon = Icons.Default.RocketLaunch,
                            label = "Impulsionar vídeo",
                            supporting = "Alcance mais pessoas com moedas",
                            labelColor = BrandOrange,
                            onClick = onPromote,
                        )
                        ActionRow(
                            icon = Icons.Default.Delete,
                            label = "Excluir vídeo",
                            supporting = "Remove do feed e do seu perfil",
                            labelColor = Color(0xFFFF6B6B),
                            onClick = onDelete,
                        )
                    } else {
                        ActionRow(
                            icon = Icons.Default.VisibilityOff,
                            label = "Não tenho interesse",
                            supporting = "Ver menos vídeos parecidos",
                            onClick = onNotInterested,
                        )
                        ActionRow(
                            icon = Icons.Default.Flag,
                            label = "Relatar",
                            onClick = onReport,
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SheetCard),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Speed, null, tint = Color.White, modifier = Modifier.size(25.dp))
                        Text(
                            "Velocidade",
                            modifier = Modifier.padding(start = 14.dp).weight(1f),
                            fontWeight = FontWeight.Bold,
                        )
                        SpeedSelector(speed = speed, onSpeedChange = onSpeedChange)
                    }

                    ActionRow(
                        icon = Icons.Default.ZoomOutMap,
                        label = if (cleanScreen) "Mostrar controles" else "Limpar tela",
                        onClick = { onCleanScreenChange(!cleanScreen) },
                    )

                    ToggleActionRow(
                        icon = Icons.Default.SwapVert,
                        label = "Rolagem automática",
                        checked = autoScrollEnabled,
                        onCheckedChange = onAutoScrollChange,
                    )

                    ActionRow(
                        icon = Icons.Default.ClosedCaption,
                        label = "Legendas e tradução",
                        supporting = when {
                            !captionsAvailable -> "Sem faixa de legenda neste vídeo"
                            captionsEnabled -> "Legendas ativadas"
                            else -> "Toque para ativar quando disponível"
                        },
                        onClick = onCaptionsClick,
                    )

                    ActionRow(
                        icon = Icons.Default.PictureInPictureAlt,
                        label = "Picture-in-picture",
                        supporting = "Continue assistindo em uma janela menor",
                        onClick = onPictureInPicture,
                    )

                    ToggleActionRow(
                        icon = Icons.Default.Headphones,
                        label = "Áudio de fundo",
                        checked = backgroundAudioEnabled,
                        onCheckedChange = onBackgroundAudioChange,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = SheetCard),
                shape = RoundedCornerShape(16.dp),
            ) {
                ActionRow(
                    icon = Icons.Default.HelpOutline,
                    label = "Por que esta publicação?",
                    onClick = onWhyThisPost,
                )
            }
        }
    }
}

@Composable
private fun SpeedSelector(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    val speeds = listOf(0.5f, 1f, 1.5f, 2f)
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = Color(0xFF454545),
    ) {
        Row(Modifier.padding(2.dp)) {
            speeds.forEach { candidate ->
                val selected = speed == candidate
                Surface(
                    modifier = Modifier.clickable { onSpeedChange(candidate) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) BrandOrange else Color.Transparent,
                ) {
                    Text(
                        text = if (candidate == 1f) "1.0×" else "${candidate}×",
                        color = if (selected) Color.White else SheetMuted,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    supporting: String? = null,
    labelColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = labelColor, modifier = Modifier.size(25.dp))
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Text(label, color = labelColor, fontWeight = FontWeight.Bold)
            if (!supporting.isNullOrBlank()) {
                Text(
                    supporting,
                    color = if (labelColor == Color.White) SheetMuted else labelColor.copy(alpha = 0.78f),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ToggleActionRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(25.dp))
        Text(
            label,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp).weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BrandOrange,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF555555),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}
