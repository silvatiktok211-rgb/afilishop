package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import androidx.media3.ui.PlayerView

/**
 * Player do feed vertical. O feed controla play/pause por gesto e esta view deixa
 * somente a timeline nativa do Media3 disponível para seek.
 *
 * Comportamento inspirado no TikTok:
 * - a timeline começa escondida;
 * - um toque no player revela o controller/timeline;
 * - enquanto o usuário arrasta, o controle permanece visível;
 * - depois de alguns segundos sem interação, ele some novamente.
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
        controllerAutoShow = false
        controllerHideOnTouch = true
        controllerShowTimeoutMs = 2_500
        hideController()
    }
}
