package com.afilishop.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close as MaterialClose
import androidx.compose.ui.graphics.vector.ImageVector

/** Mantém o ícone de fechar disponível para as telas do pacote sem duplicar vetores. */
val Icons.Filled.Close: ImageVector
    get() = Icons.Filled.MaterialClose
