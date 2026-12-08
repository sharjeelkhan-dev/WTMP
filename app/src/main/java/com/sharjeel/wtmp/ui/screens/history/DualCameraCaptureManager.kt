package com.sharjeel.wtmp.ui.screens.history

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class DualCaptureResult(
    val frontPhotoPath: String?,
    val backPhotoPath: String?,
    val errorMessage: String? = null
)

@Singleton
class DualCameraCaptureManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    suspend fun captureFrontAndBackPhotos(
        lifecycleOwner: LifecycleOwner,
        outputDir: File = File(context.filesDir, "wtmp_evidence").apply { mkdirs() }
    ): DualCaptureResult {
        val provider = getCameraProvider()
            ?: return DualCaptureResult(
                frontPhotoPath = null,
                backPhotoPath = null,
                errorMessage = "Camera provider unavailable."
            )

        val frontFile = File(
            outputDir,
            "FRONT_${System.currentTimeMillis().toString().lowercase(Locale.ROOT)}.jpg"
        )
        val frontResult = captureSingleLens(
            provider = provider,
            lifecycleOwner = lifecycleOwner,
            selector = CameraSelector.DEFAULT_FRONT_CAMERA,
            lensName = "Front camera",
            targetFile = frontFile
        )

        val backFile = File(
            outputDir,
            "BACK_${System.currentTimeMillis().toString().lowercase(Locale.ROOT)}.jpg"
        )
        val backResult = captureSingleLens(
            provider = provider,
            lifecycleOwner = lifecycleOwner,
            selector = CameraSelector.DEFAULT_BACK_CAMERA,
            lensName = "Back camera",
            targetFile = backFile
        )

        val errors = listOfNotNull(frontResult.second, backResult.second)
        return DualCaptureResult(
            frontPhotoPath = frontResult.first,
            backPhotoPath = backResult.first,
            errorMessage = errors.takeIf { it.isNotEmpty() }?.joinToString(" | ")
        )
    }

    private suspend fun getCameraProvider(): ProcessCameraProvider? =
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener(
                {
                    runCatching { cont.resume(future.get()) }
                        .onFailure { cont.resume(null) }
                },
                ContextCompat.getMainExecutor(context)
            )
        }

    private suspend fun captureSingleLens(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        selector: CameraSelector,
        lensName: String,
        targetFile: File
    ): Pair<String?, String?> = suspendCancellableCoroutine { cont ->
        val hasLens = runCatching { provider.hasCamera(selector) }.getOrDefault(false)
        if (!hasLens) {
            cont.resume(null to "$lensName unavailable")
            return@suspendCancellableCoroutine
        }

        val imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()

        val mainExecutor = ContextCompat.getMainExecutor(context)
        mainExecutor.execute {
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, imageCapture)
            }.onFailure { err ->
                if (cont.isActive) {
                    cont.resume(null to (err.localizedMessage ?: "Failed to bind camera"))
                }
                return@execute
            }

            val outputOptions = ImageCapture.OutputFileOptions.Builder(targetFile).build()
            imageCapture.takePicture(
                outputOptions,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        runCatching { provider.unbindAll() }
                        if (cont.isActive) {
                            cont.resume(targetFile.absolutePath to null)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        runCatching { provider.unbindAll() }
                        if (targetFile.exists()) {
                            targetFile.delete()
                        }
                        if (cont.isActive) {
                            cont.resume(
                                null to (exception.localizedMessage ?: "Capture failed")
                            )
                        }
                    }
                }
            )
        }
    }
}