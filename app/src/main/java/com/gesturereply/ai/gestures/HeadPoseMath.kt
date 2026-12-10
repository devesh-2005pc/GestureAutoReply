package com.gesturereply.ai.gestures

import kotlin.math.atan2
import kotlin.math.hypot

data class HeadPoseSample(
    val pitchDeg: Float,
    val yawDeg: Float,
    val rollDeg: Float
)

/**
 * Pure JVM math utilities for extracting head orientation from MediaPipe's
 * 4x4 column-major facial transformation matrix and smile score from blendshapes.
 */
object HeadPoseMath {

    /**
     * Extracts pitch (up/down), yaw (left/right), and roll (tilt) in degrees
     * from a 16-element column-major 4x4 transformation matrix.
     *
     * Sign convention (mirrored front-camera view):
     * - Positive pitch: head tilted UP
     * - Negative pitch: head tilted DOWN
     * - Negative yaw: head turned LEFT
     */
    fun extractEulerAngles(matrix4x4: FloatArray): HeadPoseSample? {
        if (matrix4x4.size < 16) return null

        // Column-major indexing: R[row][col] = m[col * 4 + row]
        val r00 = matrix4x4[0].toDouble()
        val r10 = matrix4x4[1].toDouble()
        val r20 = matrix4x4[2].toDouble()

        val r21 = matrix4x4[6].toDouble()
        val r12 = matrix4x4[9].toDouble()
        val r22 = matrix4x4[10].toDouble()

        val sy = hypot(r00, r10)
        val singular = sy < 1e-6

        val pitchRad: Double
        val yawRad: Double
        val rollRad: Double

        if (!singular) {
            pitchRad = atan2(r21, r22)
            yawRad = atan2(-r20, sy)
            rollRad = atan2(r10, r00)
        } else {
            pitchRad = atan2(-r12, r12.coerceAtLeast(1e-6))
            yawRad = atan2(-r20, sy)
            rollRad = 0.0
        }

        return HeadPoseSample(
            pitchDeg = Math.toDegrees(pitchRad).toFloat(),
            yawDeg = Math.toDegrees(yawRad).toFloat(),
            rollDeg = Math.toDegrees(rollRad).toFloat()
        )
    }

    /**
     * Computes average smile intensity [0f..1f] from ARKit-compatible MediaPipe blendshapes.
     */
    fun extractSmileScore(blendshapeScores: Map<String, Float>): Float {
        val left = blendshapeScores["mouthSmileLeft"] ?: 0f
        val right = blendshapeScores["mouthSmileRight"] ?: 0f
        return ((left + right) * 0.5f).coerceIn(0f, 1f)
    }
}
