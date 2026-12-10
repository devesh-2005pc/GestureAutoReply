package com.gesturereply.ai.gestures

import com.gesturereply.ai.data.GestureCommand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class GestureDetectionState(
    val faceDetected: Boolean = false,
    val isCalibrated: Boolean = false,
    val activeGesture: GestureCommand? = null,
    val confirmHoldProgress: Float = 0f,
    val lowLightWarning: Boolean = false,
    val pitchDeltaDeg: Float = 0f,
    val yawDeltaDeg: Float = 0f,
    val smileScore: Float = 0f,
    val errorMessage: String? = null
)

/**
 * Contract for MediaPipe Face Landmarker gesture stabilization & calibration (implemented in Phase 2).
 */
interface GestureRecognitionEngine {
    val state: StateFlow<GestureDetectionState>
    val commands: Flow<GestureCommand>
    fun recalibrateNeutralPose()
    fun reset()
}
