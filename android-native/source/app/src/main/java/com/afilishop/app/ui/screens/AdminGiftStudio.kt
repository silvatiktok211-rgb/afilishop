package com.afilishop.app.ui.screens

import android.net.Uri
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.PermissionRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private class GiftStudioSession {
    var web: WebView? = null
    var chooser: ValueCallback<Array<Uri>>? = null
    var image: Uri? = null
    var video: Uri? = null
    var choosingImage = false
    var active = true
    var draft: String? = null
}

private data class StudioPublish(
    val name: String, val points: Int, val order: Int,
    val video: Uri, val image: Uri?, val generated: String,
)

@Composable
internal fun AdminGiftStudio(viewModel: AfiliShopViewModel, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    val session = remember { GiftStudioSession() }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<StudioPublish?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = session.chooser
        session.chooser = null
        val type = uri?.let { context.contentResolver.getType(it) }
        val accepted = uri?.scheme == "content" && if (session.choosingImage) {
            type in setOf("image/png", "image/jpeg", "image/webp")
        } else type in setOf("video/webm", "video/mp4")
        if (accepted && uri != null) {
            if (session.choosingImage) session.image = uri else session.video = uri
            callback?.onReceiveValue(arrayOf(uri))
        } else {
            callback?.onReceiveValue(null)
            if (uri != null) message = "Formato de arquivo não suportado."
        }
    }
    val saveDraft = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val draft = session.draft
        session.draft = null
        if (uri != null && draft != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(draft.toByteArray(Charsets.UTF_8)) }
                        ?: error("Não foi possível abrir o arquivo.")
                }
                message = "Rascunho exportado."
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = "Não foi possível salvar o rascunho." }
        }
    }

    DisposableEffect(session) {
        onDispose {
            session.active = false
            session.chooser?.onReceiveValue(null)
            session.chooser = null
            session.web?.apply {
                removeJavascriptInterface("AfiliStudio")
                stopLoading()
                onPause()
                destroy()
            }
            session.web = null
        }
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack, enabled = !busy) { Text("Voltar ao painel") }
            if (busy) CircularProgressIndicator(Modifier.size(24.dp))
        }
        if (message.isNotBlank()) Text(message, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurface)
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    session.web = this
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = true
                    settings.blockNetworkLoads = true
                    settings.domStorageEnabled = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = true
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
                        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                            session.chooser?.onReceiveValue(null)
                            if (busy) { callback.onReceiveValue(null); return true }
                            session.chooser = callback
                            session.choosingImage = params.acceptTypes.any { it.startsWith("image/") }
                            picker.launch(if (session.choosingImage) arrayOf("image/png","image/jpeg","image/webp") else arrayOf("video/mp4","video/webm"))
                            return true
                        }
                    }
                    addJavascriptInterface(object {
                        @JavascriptInterface fun saveDraft(json: String) {
                            if (json.length > 16000) return
                            post {
                                if (session.active && !busy) {
                                    session.draft = json
                                    saveDraft.launch("afilishop_presente_rascunho.json")
                                }
                            }
                        }
                        @JavascriptInterface fun requestPublish(json: String, png: String) {
                            if (json.length > 16000 || png.length > 2_500_000) return
                            post {
                                if (!session.active || busy || pending != null) return@post
                                val item = runCatching {
                                    val obj = JSONObject(json)
                                    val name = obj.getString("name").trim()
                                    val points = obj.getInt("points")
                                    val order = obj.getInt("order")
                                    val video = requireNotNull(session.video)
                                    require(name.isNotBlank() && name.length <= 60 && points in 1..1_000_000 && order in 0..9999)
                                    require(png.isEmpty() || png.startsWith("data:image/png;base64,"))
                                    require(png.isNotEmpty() || session.image != null)
                                    StudioPublish(name, points, order, video, session.image, png)
                                }.getOrNull()
                                if (item == null) message = "Confira os dados, a capa e o vídeo." else pending = item
                            }
                        }
                    }, "AfiliStudio")
                    val html = ctx.assets.open("gift_studio.html").bufferedReader().use { it.readText() }
                    loadDataWithBaseURL("https://studio.afilishop.invalid/", html, "text/html", "UTF-8", null)
                }
            },
        )
    }
    pending?.let { item ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Publicar presente?") },
            text = { Text("${item.name} · ${item.points} pontos. O vídeo original e a capa serão enviados ao catálogo das lives. Nenhum presente será comprado agora.") },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    busy = true
                    scope.launch {
                        var temporary: File? = null
                        try {
                            val cover = if (item.generated.isNotEmpty()) withContext(Dispatchers.IO) {
                                val bytes = Base64.decode(item.generated.substringAfter(','), Base64.DEFAULT)
                                require(bytes.size in 1..2_000_000)
                                val file = File.createTempFile("gift-cover-", ".png", context.cacheDir)
                                temporary = file
                                file.writeBytes(bytes)
                                Uri.fromFile(file)
                            } else requireNotNull(item.image)
                            val imageType = if (item.generated.isNotEmpty()) "image/png" else context.contentResolver.getType(cover).orEmpty()
                            val videoType = context.contentResolver.getType(item.video).orEmpty()
                            viewModel.publishStudioGift(item.name, item.points, item.order, cover, imageType, item.video, videoType)
                            message = "Presente publicado e confirmado no catálogo."
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: Exception) {
                            message = if (error is IllegalArgumentException || error is IllegalStateException)
                                error.message ?: "Publicação não confirmada." else "Publicação não confirmada. Confira o catálogo antes de repetir."
                        } finally {
                            temporary?.delete()
                            busy = false
                        }
                    }
                }) { Text("Publicar") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancelar") } },
        )
    }
}
