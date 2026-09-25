package com.afilishop.app.media

import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Owns only the use cases created for one visit/mode of the publishing screen. */
internal class NativeCameraSession(
    val camera: Camera,
    val imageCapture: ImageCapture?,
    val videoCapture: VideoCapture<Recorder>?,
    val canSwitchCamera: Boolean,
    private val provider: ProcessCameraProvider,
    private val useCases: Array<UseCase>,
) {
    private var closed = false

    fun close() {
        if (closed) return
        closed = true
        runCatching { camera.cameraControl.enableTorch(false) }
        provider.unbind(*useCases)
    }
}

internal suspend fun openNativeCamera(
    context: Context,
    lifecycleOwner: LifecycleOwner,
    view: PreviewView,
    requestedLens: Int,
    photoMode: Boolean,
): NativeCameraSession {
    val provider = ProcessCameraProvider.getInstance(context).awaitCameraResult()
    val cameras = provider.availableCameraInfos
    check(cameras.isNotEmpty()) { "O Android não disponibilizou a câmera neste momento." }
    fun lens(info: androidx.camera.core.CameraInfo): Int =
        runCatching { info.lensFacing }.getOrDefault(CameraSelector.LENS_FACING_UNKNOWN)
    val canSwitch = cameras.any { lens(it) == CameraSelector.LENS_FACING_BACK } &&
        cameras.any { lens(it) == CameraSelector.LENS_FACING_FRONT }
    val orderedCameras = cameras.sortedBy { if (lens(it) == requestedLens) 0 else 1 }
    var lastFailure: Exception? = null

    // Retry supported resolutions before moving to another camera. A failed HD
    // combination does not mean the device has no camera or cannot record video.
    for (info in orderedCameras) {
        val qualities: List<Quality?> = if (photoMode) {
            listOf(null)
        } else {
            val supported = runCatching {
                Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
            }.getOrDefault(emptyList())
            listOf(Quality.HD, Quality.SD, Quality.FHD, Quality.UHD)
                .filter { it in supported } + listOf(null) // Last try: CameraX defaults.
        }
        for (quality in qualities) {
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            var cases = arrayOf<UseCase>(preview)
            try {
                val photo = if (photoMode) {
                    ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                } else null
                val video = if (!photoMode) {
                    val builder = Recorder.Builder()
                    if (quality != null) builder.setQualitySelector(QualitySelector.from(quality))
                    VideoCapture.withOutput(builder.build())
                } else null
                cases = if (photo != null) arrayOf(preview, photo) else arrayOf(preview, requireNotNull(video))
                val camera = provider.bindToLifecycle(lifecycleOwner, info.cameraSelector, *cases)
                return NativeCameraSession(camera, photo, video, canSwitch, provider, cases)
            } catch (cancelled: CancellationException) {
                provider.unbind(*cases)
                throw cancelled
            } catch (failure: Exception) {
                provider.unbind(*cases)
                lastFailure = failure
            }
        }
    }
    throw IllegalStateException("Não foi possível abrir este modo de captura agora.", lastFailure)
}

/** Await the real result (including torch/zoom errors) without blocking the main thread. */
internal suspend fun <T> ListenableFuture<T>.awaitCameraResult(): T = suspendCancellableCoroutine { continuation ->
    addListener({
        if (continuation.isActive) {
            try {
                continuation.resume(get())
            } catch (failure: Exception) {
                continuation.resumeWithException(failure.cause ?: failure)
            }
        }
    }, Executor { it.run() })
    // CameraProvider initialization is shared; cancelling this waiter must not cancel it.
}
