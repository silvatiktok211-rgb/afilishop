package com.afilishop.app.ui

import com.afilishop.app.model.Product
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.SocialVideoInsert
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PublicationStage { IDLE, SELECTING, PREVIEW, UPLOADING, PUBLISHING, SUCCESS, ERROR }

data class PublicationMedia(val uri: String, val contentType: String, val extension: String)

data class PublicationState(
    val id: String = UUID.randomUUID().toString(),
    val ownerId: String? = null,
    val stage: PublicationStage = PublicationStage.IDLE,
    val video: PublicationMedia? = null,
    val cover: PublicationMedia? = null,
    val description: String = "",
    val product: Product? = null,
    val externalUrl: String = "",
    val externalTitle: String = "",
    val acceptedGuidelines: Boolean = false,
    val progress: Float? = null,
    val message: String? = null,
    val publishedVideo: SocialVideo? = null,
    val commitAttempted: Boolean = false,
) {
    val busy: Boolean get() = stage in setOf(PublicationStage.UPLOADING, PublicationStage.PUBLISHING)
    val editable: Boolean get() = !busy && !commitAttempted && stage != PublicationStage.SUCCESS
}

interface PublicationBackend {
    suspend fun upload(ownerId: String, path: String, media: PublicationMedia, progress: (Float?) -> Unit): String
    suspend fun publish(request: SocialVideoInsert): SocialVideo
    suspend fun find(id: String, ownerId: String): SocialVideo?
    suspend fun delete(path: String)
}

/** A retained, single publication operation. Compose never starts network writes from an effect. */
class PublicationController(
    private val scope: CoroutineScope,
    private val backend: PublicationBackend,
    private val currentUserId: () -> String?,
    private val onPublished: (SocialVideo) -> Unit,
) {
    private val mutableState = MutableStateFlow(PublicationState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    private var uploadedVideo: String? = null
    private var uploadedCover: String? = null
    private val uploadedPaths = mutableSetOf<String>()

    fun select(media: PublicationMedia, cover: Boolean = false) {
        val owner = currentUserId() ?: return fail("Entre na sua conta para publicar.")
        val old = state.value
        if (!old.editable) return
        if (old.ownerId != null && old.ownerId != owner) discard()
        val changed = if (cover) state.value.cover != media else state.value.video != media
        if (changed) {
            val previous = if (cover) uploadedCover else uploadedVideo
            if (cover) uploadedCover = null else uploadedVideo = null
            previous?.let { url ->
                val path = uploadedPaths.firstOrNull { url.endsWith(it) }
                if (path != null) { uploadedPaths.remove(path); scope.launch { runCatching { backend.delete(path) } } }
            }
        }
        mutableState.update {
            it.copy(ownerId = owner, stage = PublicationStage.PREVIEW, message = null,
                video = if (cover) it.video else media, cover = if (cover) media else it.cover)
        }
    }

    fun edit(transform: (PublicationState) -> PublicationState) {
        if (state.value.editable) mutableState.update(transform)
    }

    fun fail(message: String) {
        if (!state.value.busy) mutableState.update { it.copy(stage = PublicationStage.ERROR, message = message) }
    }

    fun removeCover() {
        if (!state.value.editable) return
        val url = uploadedCover
        uploadedCover = null
        url?.let { old -> uploadedPaths.firstOrNull { old.endsWith(it) }?.let { path ->
            uploadedPaths.remove(path); scope.launch { runCatching { backend.delete(path) } }
        } }
        edit { it.copy(cover = null, message = null) }
    }

    fun discard() {
        if (state.value.busy || state.value.commitAttempted) return
        val paths = uploadedPaths.toList()
        uploadedPaths.clear()
        uploadedVideo = null
        uploadedCover = null
        mutableState.value = PublicationState()
        scope.launch { paths.forEach { runCatching { backend.delete(it) } } }
    }

    fun consumeSuccess() {
        if (state.value.stage != PublicationStage.SUCCESS) return
        uploadedPaths.clear() // These objects now belong to the persisted video.
        uploadedVideo = null
        uploadedCover = null
        mutableState.value = PublicationState()
    }

    fun cancelUpload() {
        if (state.value.stage == PublicationStage.UPLOADING) job?.cancel()
    }

    fun signOut() {
        job?.cancel()
        job = null
        uploadedPaths.clear()
        uploadedVideo = null
        uploadedCover = null
        mutableState.value = PublicationState()
    }

    fun publish() {
        val draft = state.value
        if (draft.busy || draft.stage == PublicationStage.SUCCESS || job?.isActive == true) return
        val owner = currentUserId()
        if (owner == null || owner != draft.ownerId) return fail("Entre na conta que criou este rascunho.")
        val media = draft.video ?: return fail("Grave ou escolha um vídeo antes de publicar.")
        if (!draft.acceptedGuidelines) return fail("Confirme que pode publicar este conteúdo.")
        if (draft.externalUrl.isNotBlank() && !validProductLink(draft.externalUrl)) {
            return fail("Informe um link HTTPS válido para o produto.")
        }
        mutableState.update { it.copy(stage = if (it.commitAttempted) PublicationStage.PUBLISHING else PublicationStage.UPLOADING, message = null, progress = null) }
        job = scope.launch {
            try {
                if (draft.commitAttempted) {
                    backend.find(draft.id, owner)?.let { complete(draft.id, owner, it); return@launch }
                }
                fun ensureOwner() { check(currentUserId() == owner && state.value.id == draft.id) { "A conta mudou. Entre novamente para publicar." } }
                ensureOwner()
                if (uploadedVideo == null) {
                    val path = "$owner/posts/${draft.id}-${UUID.randomUUID()}.${media.extension}"
                    uploadedPaths.add(path)
                    val uploaded = backend.upload(owner, path, media) { progress ->
                        mutableState.update { if (it.id == draft.id) it.copy(progress = progress) else it }
                    }
                    ensureOwner()
                    uploadedVideo = uploaded
                }
                ensureOwner()
                val cover = draft.cover
                if (cover != null && uploadedCover == null) {
                    val path = "$owner/posts/${draft.id}-cover-${UUID.randomUUID()}.${cover.extension}"
                    uploadedPaths.add(path)
                    val uploaded = backend.upload(owner, path, cover) { progress ->
                        mutableState.update { if (it.id == draft.id) it.copy(progress = progress, message = "Enviando capa…") else it }
                    }
                    ensureOwner()
                    uploadedCover = uploaded
                }
                ensureOwner()
                mutableState.update { it.copy(stage = PublicationStage.PUBLISHING, commitAttempted = true, progress = null, message = "Confirmando publicação…") }
                val product = draft.product
                val video = backend.publish(SocialVideoInsert(
                    userId = owner, videoUrl = requireNotNull(uploadedVideo),
                    description = draft.description.trim().ifBlank { null },
                    productId = product?.id,
                    productExternalUrl = product?.affiliateUrl ?: draft.externalUrl.trim().ifBlank { null },
                    productTitle = product?.title ?: draft.externalTitle.trim().ifBlank { null },
                    productPrice = product?.price, productImage = product?.imageUrl,
                    thumbnailUrl = uploadedCover, id = draft.id,
                ))
                complete(draft.id, owner, video)
            } catch (cancelled: CancellationException) {
                if (state.value.id == draft.id && !state.value.commitAttempted) {
                    mutableState.update { it.copy(stage = PublicationStage.ERROR, progress = null, message = "Envio cancelado. Seu rascunho foi mantido.") }
                }
                throw cancelled
            } catch (error: Exception) {
                if (state.value.id == draft.id) mutableState.update {
                    it.copy(stage = PublicationStage.ERROR, progress = null,
                        message = if (it.commitAttempted) "Não foi possível confirmar a publicação. Toque em Verificar publicação para consultar o mesmo vídeo sem duplicar."
                        else error.message ?: "Falha no envio. Tente novamente.")
                }
            }
        }
    }

    private fun complete(id: String, owner: String, video: SocialVideo) {
        if (state.value.id != id || currentUserId() != owner) return
        mutableState.update { it.copy(stage = PublicationStage.SUCCESS, publishedVideo = video, message = "Publicação criada.", progress = null) }
        val orphaned = uploadedPaths.filter { path -> !video.videoUrl.endsWith(path) && video.thumbnailUrl?.endsWith(path) != true }
        scope.launch { orphaned.forEach { runCatching { backend.delete(it) } } }
        onPublished(video)
    }
}

internal fun validProductLink(value: String): Boolean = runCatching {
    val uri = java.net.URI(value.trim())
    uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)
