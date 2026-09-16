package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.View
import androidx.media3.ui.PlayerView

/**
 * Player do feed vertical. O feed controla play/pause por gesto, enquanto esta view
 * mantém somente a timeline nativa do Media3 disponível para seek, estilo TikTok.
 *
 * O controller customizado contém apenas a barra de tempo. Por isso ele deve ficar
 * permanentemente visível: a linha é discreta em repouso e o próprio DefaultTimeBar
 * aumenta o scrubber quando o usuário segura/arrasta.
 */
class AfiliVideoPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : PlayerView(context, attrs, defStyleAttr) {

    private fun keepTimelineVisible() {
        useController = true
        controllerShowTimeoutMs = 0
        controllerHideOnTouch = false
        controllerAutoShow = true
        showController()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setBackgroundColor(Color.BLACK)
        setShutterBackgroundColor(Color.BLACK)
        keepTimelineVisible()
        post { keepTimelineVisible() }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) post { keepTimelineVisible() }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == View.VISIBLE) post { keepTimelineVisible() }
    }
}
