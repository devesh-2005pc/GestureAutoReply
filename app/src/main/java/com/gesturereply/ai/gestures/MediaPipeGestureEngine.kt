package com.gesturereply.ai.gestures

import android.content.Context
import android.os.SystemClock
import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.settings.UserSettings
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real-time MediaPipe FaceLandmarker gesture recognition engine.
 * Processes camera frames asynchronously off the main thread.
 */
class MediaPipeGestureEngine(
    private val context: Context,
    initialSettings: UserSettings = UserSettings()
) : GestureRecognitionEngine {

    private val stabilizer = GestureStabilizer(initialSettings)
    private val _state = MutableStateFlow(GestureDetectionState())
    override val state: StateFlow<GestureDetectionState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<GestureCommand>(
        replay = 0,
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val commands: Flow<GestureCommand> = _commands.asSharedFlow()

    @Volatile
    private var faceLandmarker: FaceLandmarker? = null

    @Volatile
    private var lastLowLightFlag = false

    private val isClosed = AtomicBoolean(false)
    private var lastFrameTimestampMs = 0L

    fun initialize(): Result<Unit> {
        if (faceLandmarker != null) return Result.success(Unit)
        isClosed.set(false)
        return runCatching {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(MODEL_ASSET_PATH)
                .build()

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .setResultListener { result, _ ->
                    handleResult(result)
                }
                .setErrorListener { error ->
                    _state.value = _state.value.copy(
                        errorMessage = error.localizedMessage ?: "MediaPipe inference error"
                    )
                }
                .build()

            faceLandmarker = FaceLandmarker.createFromOptions(context.applicationContext, options)
            _state.value = _state.value.copy(errorMessage = null)
        }.onFailure { throwable ->
            _state.value = _state.value.copy(
                errorMessage = "Failed to initialize FaceLandmarker: ${throwable.localizedMessage}"
            )
        }
    }

    fun updateSettings(settings: UserSettings) {
        stabilizer.updateSettings(settings)
    }

    fun processImage(mpImage: MPImage, lowLightWarning: Boolean) {
        if (isClosed.get()) return
        val landmarker = faceLandmarker ?: return

        lastLowLightFlag = lowLightWarning
        // MediaPipe LIVE_STREAM requires strictly increasing timestamps
        val now = SystemClock.uptimeMillis()
        val monotonicTimestamp = if (now <= lastFrameTimestampMs) lastFrameTimestampMs + 1 else now
        lastFrameTimestampMs = monotonicTimestamp

        try {
            landmarker.detectAsync(mpImage, monotonicTimestamp)
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                errorMessage = e.localizedMessage ?: "Frame detection failed"
            )
        }
    }

    private fun handleResult(result: FaceLandmarkerResult) {
        if (isClosed.get()) return
        val timestampMs = SystemClock.uptimeMillis()

        val matricesOpt = result.facialTransformationMatrixes()
        val hasFace = result.faceLandmarks().isNotEmpty() &&
            matricesOpt.isPresent &&
            matricesOpt.get().isNotEmpty()

        if (!hasFace) {
            val out = stabilizer.onFaceLost(timestampMs, lowLightWarning = lastLowLightFlag)
            _state.value = out.detectionState
            return
        }

        val pose = HeadPoseMath.extractEulerAngles(matricesOpt.get()[0])
        if (pose == null) {
            val out = stabilizer.onFaceLost(timestampMs, lowLightWarning = lastLowLightFlag)
            _state.value = out.detectionState
            return
        }

        val blendshapesMap = buildMap {
            val blendshapesOpt = result.faceBlendshapes()
            if (blendshapesOpt.isPresent && blendshapesOpt.get().isNotEmpty()) {
                for (category in blendshapesOpt.get()[0]) {
                    put(category.categoryName(), category.score())
                }
            }
        }
        val smileScore = HeadPoseMath.extractSmileScore(blendshapesMap)

        val out = stabilizer.onFrame(
            timestampMs = timestampMs,
            rawPitchDeg = pose.pitchDeg,
            rawYawDeg = pose.yawDeg,
            rawSmileScore = smileScore,
            lowLightWarning = lastLowLightFlag
        )
        _state.value = out.detectionState
        out.emittedCommand?.let { _commands.tryEmit(it) }
    }

    override fun recalibrateNeutralPose() {
        stabilizer.requestRecalibration()
        _state.value = _state.value.copy(isCalibrated = false)
    }

    override fun reset() {
        stabilizer.reset()
        _state.value = GestureDetectionState()
    }

    fun release() {
        isClosed.set(true)
        try {
            faceLandmarker?.close()
        } catch (_: Exception) {
        } finally {
            faceLandmarker = null
        }
        reset()
    }

    private companion object {
        const val MODEL_ASSET_PATH = "face_landmarker.task"
    }
}
