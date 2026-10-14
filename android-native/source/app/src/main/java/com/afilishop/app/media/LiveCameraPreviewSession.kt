package com.afilishop.app.media

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/** Preview only: no recording, microphone, channel token or server-side live. */
internal class LiveCameraPreviewSession(
    private val camera: Camera,
    private val provider: ProcessCameraProvider,
    private val preview: Preview,
    val frontCamera: Boolean,
    val canSwitchCamera: Boolean,
) {
    private var closed = false
    val cameraState get() = camera.cameraInfo.cameraState

    fun close() {
        if (closed) return
        provider.unbind(preview)
        closed = true
    }

    /** CameraX must release the physical device before Agora starts capturing it. */
    suspend fun releaseForBroadcast() {
        close()
        withTimeout(3_000) {
            val state = camera.cameraInfo.cameraState
            suspendCancellableCoroutine<Unit> { continuation ->
                val observer = object : Observer<CameraState> {
                    override fun onChanged(value: CameraState) {
                        if (value.type == CameraState.Type.CLOSED && continuation.isActive) {
                            state.removeObserver(this)
                            continuation.resume(Unit)
                        }
                    }
                }
                state.observeForever(observer)
                continuation.invokeOnCancellation { state.removeObserver(observer) }
            }
        }
    }
}

internal suspend fun openLiveCameraPreview(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    view: PreviewView,
    frontCamera: Boolean,
): LiveCameraPreviewSession {
    val provider = ProcessCameraProvider.getInstance(context).awaitCameraResult()
    val front = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
    val back = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
    check(front || back) { "Nenhuma câmera disponível neste aparelho." }
    val actualFront = if (frontCamera) front else !back
    val selector = if (actualFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    val preview = Preview.Builder().setTargetRotation(view.display?.rotation ?: android.view.Surface.ROTATION_0)
        .build().also { it.setSurfaceProvider(view.surfaceProvider) }
    try {
        val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
        return LiveCameraPreviewSession(camera, provider, preview, actualFront, front && back)
    } catch (failure: Exception) {
        provider.unbind(preview)
        throw failure
    }
}
