package com.afilishop.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opens only ordinary web links. Product/banner data can come from remote
 * content, so never allow an arbitrary URI scheme to become an implicit Intent.
 */
fun Context.openHttpUrl(rawUrl: String): Boolean {
    val uri = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return false
    if (uri.host.isNullOrBlank()) return false

    val needsNewTask = this !is Activity
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        startActivity(intent)
        true
    }.getOrDefault(false)
}

fun Context.sharePlainText(
    text: String,
    chooserTitle: String,
    subject: String? = null,
): Boolean {
    if (text.isBlank()) return false
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        subject?.takeIf(String::isNotBlank)?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val needsNewTask = this !is Activity
    val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
        if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        startActivity(chooser)
        true
    }.getOrDefault(false)
}
