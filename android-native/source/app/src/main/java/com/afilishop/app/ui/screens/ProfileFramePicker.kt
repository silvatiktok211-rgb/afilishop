package com.afilishop.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/** Retained only for source compatibility; no picker or frame setting is exposed. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ProfileFramePicker(userId: String, avatarUrl: String?, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onDismiss() }
}
