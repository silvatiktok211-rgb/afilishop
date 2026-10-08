package com.afilishop.app.data

import android.content.Context
import java.time.Instant
import java.time.OffsetDateTime

/** Personal inbox visibility survives refresh/restart and never affects the other participant. */
internal class ConversationVisibilityStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("conversation_visibility", Context.MODE_PRIVATE)
    private fun key(userId: String, conversationId: String) = "$userId:$conversationId"

    fun hiddenAt(userId: String, conversationId: String): String? =
        preferences.getString(key(userId, conversationId), null)

    fun setHidden(userId: String, conversationId: String, hidden: Boolean): Boolean {
        val edit = preferences.edit()
        if (hidden) edit.putString(key(userId, conversationId), Instant.now().toString())
        else edit.remove(key(userId, conversationId))
        return edit.commit()
    }
}

internal fun conversationHiddenAt(hiddenAt: String?, lastMessageAt: String?): Boolean {
    fun instant(value: String?): Instant? = value?.let {
        runCatching { Instant.parse(it) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull()
    }
    val hidden = instant(hiddenAt) ?: return false
    val last = instant(lastMessageAt)
    return last == null || !last.isAfter(hidden)
}
