package com.gesturereply.ai.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.gesturereply.ai.gestures.MediaPipeGestureEngine
import com.google.mediapipe.framework.image.BitmapImageBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CameraX front-camera controller that binds Preview + ImageAnalysis
 * and feeds upright, mirrored RGBA frames to MediaPipeGestureEngine on a background thread.
 */
class CameraXSessionController(
    private val context: Context,
    private val gestureEngine: MediaPipeGestureEngine
) : CameraSessionController {

    private val _sessionState = MutableStateFlow(CameraSessionState.IDLE)
    override val sessionState: StateFlow<CameraSessionState> = _sessionState.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    override val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private var analysisExecutor: ExecutorService? = null
    private var lastAnalyzedAtMs = 0L

    override fun start(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            _sessionState.value = CameraSessionState.PERMISSION_DENIED
            _errorMessage.value = "Camera permission is required to detect facial gestures."
            return
        }

        _sessionState.value = CameraSessionState.INITIALIZING
        _errorMessage.value = null

        val initResult = gestureEngine.initialize()
        if (initResult.isFailure) {
            _sessionState.value = CameraSessionState.ERROR
            _errorMessage.value = initResult.exceptionOrNull()?.localizedMessage
                ?: "Unable to initialize MediaPipe Face Landmarker."
            return
        }

        if (analysisExecutor == null || analysisExecutor?.isShutdown == true) {
            analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "GestureCameraAnalysis").apply { isDaemon = true }
            }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val selector = when {
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                            CameraSelector.DEFAULT_BACK_CAMERA
                        else -> {
                            _sessionState.value = CameraSessionState.ERROR
                            _errorMessage.value = "No usable camera hardware detected on this device."
                            return@addListener
                        }
                    }

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .build()
                        .apply {
                            if (previewView != null) {
                                surfaceProvider = previewView.surfaceProvider
                            }
                        }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()

                    val executor = analysisExecutor ?: return@addListener
                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                        analyzeFrame(imageProxy)
                    }

                    provider.unbindAll()
                    if (previewView != null) {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, imageAnalysis)
                    } else {
                        provider.bindToLifecycle(lifecycleOwner, selector, imageAnalysis)
                    }

                    _sessionState.value = CameraSessionState.RUNNING
                } catch (e: Exception) {
                    _sessionState.value = CameraSessionState.ERROR
                    _errorMessage.value = e.localizedMessage
                        ?: "Camera initialization failed or camera is in use by another app."
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun analyzeFrame(imageProxy: ImageProxy) {
        try {
            // Throttle analysis to ~15 FPS max to stay cool and battery-friendly
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastAnalyzedAtMs < MIN_FRAME_INTERVAL_MS) {
                return
            }
            lastAnalyzedAtMs = now

            val rawBitmap = imageProxy.toBitmap()
            val uprightBitmap = transformFrontFrame(
                bitmap = rawBitmap,
                rotationDegrees = imageProxy.imageInfo.rotationDegrees
            )
            if (uprightBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }

            val lowLight = isLowLight(uprightBitmap)
            val mpImage = BitmapImageBuilder(uprightBitmap).build()
            gestureEngine.processImage(mpImage, lowLightWarning = lowLight)
        } catch (_: Exception) {
            // Avoid crashing the analyzer thread on transient frame errors
        } finally {
            imageProxy.close()
        }
    }

    private fun transformFrontFrame(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) {
                postRotate(rotationDegrees.toFloat())
            }
            // Mirror horizontally to match front-camera natural user perspective
            postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            false
        )
    }

    private fun isLowLight(bitmap: Bitmap): Boolean {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return false

        val stepX = (width / 12).coerceAtLeast(1)
        val stepY = (height / 12).coerceAtLeast(1)
        var totalLuma = 0L
        var samples = 0

        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                // Rec. 601 luma approximation
                totalLuma += (299L * r + 587L * g + 114L * b) / 1000L
                samples++
                x += stepX
            }
            y += stepY
        }

        if (samples == 0) return false
        val averageLuma = totalLuma.toFloat() / samples.toFloat()
        return averageLuma < LOW_LIGHT_LUMA_THRESHOLD
    }

    override fun stop() {
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        analysisExecutor?.shutdown()
        analysisExecutor = null
        gestureEngine.release()
        _sessionState.value = CameraSessionState.IDLE
        _errorMessage.value = null
    }

    private companion object {
        const val MIN_FRAME_INTERVAL_MS = 66L
        const val LOW_LIGHT_LUMA_THRESHOLD = 42f
    }
}
