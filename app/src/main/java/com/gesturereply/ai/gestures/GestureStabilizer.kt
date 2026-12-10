package com.gesturereply.ai.gestures

import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.settings.UserSettings

data class StabilizerOutput(
    val detectionState: GestureDetectionState,
    val emittedCommand: GestureCommand?
)

/**
 * Pure stateful gesture stabilization engine:
 * - Neutral pose calibration (averages initial stable frames)
 * - Exponential Moving Average (EMA) temporal smoothing
 * - Hysteresis + per-axis latch to prevent repeated accidental triggers
 * - Sustained smile-and-hold confirmation with progress reporting
 * - Cooldown & face-loss reset
 */
class GestureStabilizer(
    private var settings: UserSettings = UserSettings()
) {
    private var hasSmoothedSample = false
    private var smoothedPitch = 0f
    private var smoothedYaw = 0f
    private var smoothedSmile = 0f

    private var neutralPitch = 0f
    private var neutralYaw = 0f
    private var isCalibrated = false
    private val calibrationBuffer = mutableListOf<Pair<Float, Float>>()

    private var lastCommandAtMs = 0L
    private var latchedHeadCommand: GestureCommand? = null
    private var smileHoldStartMs: Long? = null
    private var smileLatched = false
    private var lastFaceSeenAtMs = 0L

    fun updateSettings(newSettings: UserSettings) {
        settings = newSettings
    }

    fun requestRecalibration() {
        isCalibrated = false
        calibrationBuffer.clear()
        latchedHeadCommand = null
        smileHoldStartMs = null
        smileLatched = false
    }

    fun reset() {
        hasSmoothedSample = false
        smoothedPitch = 0f
        smoothedYaw = 0f
        smoothedSmile = 0f
        requestRecalibration()
        lastCommandAtMs = 0L
        lastFaceSeenAtMs = 0L
    }

    fun onFaceLost(timestampMs: Long, lowLightWarning: Boolean = false): StabilizerOutput {
        val elapsedSinceFace = if (lastFaceSeenAtMs == 0L) Long.MAX_VALUE else timestampMs - lastFaceSeenAtMs
        if (elapsedSinceFace >= FACE_LOSS_RESET_MS) {
            smileHoldStartMs = null
            smileLatched = false
            latchedHeadCommand = null
        }
        return StabilizerOutput(
            detectionState = GestureDetectionState(
                faceDetected = false,
                isCalibrated = isCalibrated,
                activeGesture = null,
                confirmHoldProgress = 0f,
                lowLightWarning = lowLightWarning,
                smileScore = 0f
            ),
            emittedCommand = null
        )
    }

    fun onFrame(
        timestampMs: Long,
        rawPitchDeg: Float,
        rawYawDeg: Float,
        rawSmileScore: Float,
        lowLightWarning: Boolean = false
    ): StabilizerOutput {
        lastFaceSeenAtMs = timestampMs

        if (!hasSmoothedSample) {
            smoothedPitch = rawPitchDeg
            smoothedYaw = rawYawDeg
            smoothedSmile = rawSmileScore
            hasSmoothedSample = true
        } else {
            smoothedPitch = EMA_ALPHA * rawPitchDeg + (1f - EMA_ALPHA) * smoothedPitch
            smoothedYaw = EMA_ALPHA * rawYawDeg + (1f - EMA_ALPHA) * smoothedYaw
            smoothedSmile = SMILE_EMA_ALPHA * rawSmileScore + (1f - SMILE_EMA_ALPHA) * smoothedSmile
        }

        if (!isCalibrated) {
            calibrationBuffer.add(smoothedPitch to smoothedYaw)
            if (calibrationBuffer.size >= CALIBRATION_FRAME_COUNT) {
                neutralPitch = calibrationBuffer.map { it.first }.average().toFloat()
                neutralYaw = calibrationBuffer.map { it.second }.average().toFloat()
                isCalibrated = true
                calibrationBuffer.clear()
            }
            return StabilizerOutput(
                detectionState = GestureDetectionState(
                    faceDetected = true,
                    isCalibrated = isCalibrated,
                    activeGesture = null,
                    confirmHoldProgress = 0f,
                    lowLightWarning = lowLightWarning,
                    smileScore = smoothedSmile
                ),
                emittedCommand = null
            )
        }

        val deltaPitch = smoothedPitch - neutralPitch
        val deltaYaw = smoothedYaw - neutralYaw

        val pitchEnter = settings.pitchThresholdDeg
        val pitchExit = pitchEnter * HYSTERESIS_RATIO
        val yawEnter = settings.yawThresholdDeg
        val yawExit = yawEnter * HYSTERESIS_RATIO

        // Clear head latch once head returns near neutral
        when (latchedHeadCommand) {
            GestureCommand.PREVIOUS -> if (deltaPitch < pitchExit) latchedHeadCommand = null
            GestureCommand.NEXT -> if (deltaPitch > -pitchExit) latchedHeadCommand = null
            GestureCommand.CANCEL -> if (deltaYaw > -yawExit) latchedHeadCommand = null
            else -> Unit
        }

        val cooldownElapsed = (timestampMs - lastCommandAtMs) >= settings.gestureCooldownMs
        var emitted: GestureCommand? = null
        var activeVisualGesture: GestureCommand? = latchedHeadCommand

        // 1. Check head movements (mutually exclusive with smile hold)
        if (latchedHeadCommand == null && cooldownElapsed) {
            val candidateHead = when {
                deltaPitch >= pitchEnter -> GestureCommand.PREVIOUS
                deltaPitch <= -pitchEnter -> GestureCommand.NEXT
                deltaYaw <= -yawEnter -> GestureCommand.CANCEL
                else -> null
            }
            if (candidateHead != null) {
                emitted = candidateHead
                latchedHeadCommand = candidateHead
                activeVisualGesture = candidateHead
                lastCommandAtMs = timestampMs
                smileHoldStartMs = null
                smileLatched = false
            }
        }

        // 2. Check sustained smile-and-hold confirmation if no head command fired
        var holdProgress = 0f
        if (emitted == null && latchedHeadCommand == null) {
            if (smoothedSmile >= settings.smileThreshold) {
                if (!smileLatched && cooldownElapsed) {
                    val start = smileHoldStartMs ?: timestampMs.also { smileHoldStartMs = it }
                    val elapsed = (timestampMs - start).coerceAtLeast(0L)
                    val targetHold = settings.confirmationHoldMs.coerceAtLeast(250L)
                    holdProgress = (elapsed.toFloat() / targetHold.toFloat()).coerceIn(0f, 1f)
                    activeVisualGesture = GestureCommand.CONFIRM

                    if (elapsed >= targetHold) {
                        emitted = GestureCommand.CONFIRM
                        smileLatched = true
                        lastCommandAtMs = timestampMs
                    }
                } else if (smileLatched) {
                    holdProgress = 1f
                    activeVisualGesture = GestureCommand.CONFIRM
                }
            } else if (smoothedSmile < settings.smileThreshold * SMILE_EXIT_RATIO) {
                smileHoldStartMs = null
                smileLatched = false
                holdProgress = 0f
            }
        }

        return StabilizerOutput(
            detectionState = GestureDetectionState(
                faceDetected = true,
                isCalibrated = true,
                activeGesture = activeVisualGesture,
                confirmHoldProgress = holdProgress,
                lowLightWarning = lowLightWarning,
                pitchDeltaDeg = deltaPitch,
                yawDeltaDeg = deltaYaw,
                smileScore = smoothedSmile
            ),
            emittedCommand = emitted
        )
    }

    private companion object {
        const val EMA_ALPHA = 0.35f
        const val SMILE_EMA_ALPHA = 0.45f
        const val HYSTERESIS_RATIO = 0.55f
        const val SMILE_EXIT_RATIO = 0.80f
        const val CALIBRATION_FRAME_COUNT = 5
        const val FACE_LOSS_RESET_MS = 450L
    }
}
