package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.media3.ui.PlayerView

/**
 * Player do feed vertical com controles discretos, inspirado no comportamento
 * de apps de vídeo curto:
 * - a timeline começa escondida;
 * - tocar no vídeo revela os controles;
 * - durante o arraste o controller permanece visível;
 * - após 2,5s sem interação ele some novamente;
 * - fundo e shutter permanecem pretos para evitar flashes/vazamento entre vídeos.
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
        controllerHideOnTouch = false
        controllerShowTimeoutMs = 2_500
        hideController()
    }

    fun revealControls() {
        useController = true
        controllerShowTimeoutMs = 2_500
        showController()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_MOVE -> revealControls()
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                controllerShowTimeoutMs = 2_500
                showController()
            }
        }
        return super.onTouchEvent(event)
    }
}
