package com.afilishop.app.ui.components

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.media3.ui.PlayerView

/** Compose owns the feed gestures and overlays; native controls must stay hidden. */
class AfiliVideoPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : PlayerView(context, attrs, defStyleAttr) {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setBackgroundColor(Color.BLACK)
        setShutterBackgroundColor(Color.BLACK)
        useController = false
        controllerAutoShow = false
        hideController()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = false
}
