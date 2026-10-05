package com.afilishop.app.notifications

import android.app.NotificationManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** In-memory only: backgrounding/process death never leaves a conversation muted. */
internal object VisibleConversation {
    private data class Visit(val owner: Any, val route: String)
    @Volatile private var visit: Visit? = null

    @Synchronized fun show(owner: Any, conversationId: String) {
        visit = Visit(owner, "conversation/$conversationId")
    }
    @Synchronized fun hide(owner: Any) {
        if (visit?.owner === owner) visit = null
    }
    fun isVisible(route: String?): Boolean = route != null && visit?.route == route
}

@Composable
internal fun TrackVisibleConversation(conversationId: String, viewerId: String?) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    DisposableEffect(lifecycleOwner, conversationId, viewerId) {
        val lease = Any()
        fun update() {
            if (viewerId != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                VisibleConversation.show(lease, conversationId)
                val tag = conversationNotificationKey("message", "conversation/$conversationId")!!
                context.getSystemService(NotificationManager::class.java).cancel(tag, tag.hashCode())
            } else {
                VisibleConversation.hide(lease)
            }
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycleOwner.lifecycle.addObserver(observer)
        update()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            VisibleConversation.hide(lease)
        }
    }
}
