package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import androidx.media3.ui.PlayerView

/**
 * Player do feed vertical. O feed controla play/pause por gesto, enquanto esta view
 * mantém somente a timeline nativa do Media3 disponível para seek, estilo TikTok.
 *
 * VideosScreen desativa o controller ao inflar a view para esconder os controles
 * padrão antigos. Reativamos no attach porque o layout do controller contém apenas
 * a barra de tempo, sem botões de transporte.
 */
class AfiliVideoPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : PlayerView(context, attrs, defStyleAttr) {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setBackgroundColor(Color.BLACK)
        setShutterBackgroundColor(Color.BLACK)
        useController = true
        controllerShowTimeoutMs = 0
        controllerHideOnTouch = false
        showController()
    }
}
