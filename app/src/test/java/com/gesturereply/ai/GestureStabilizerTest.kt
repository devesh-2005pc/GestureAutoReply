package com.gesturereply.ai

import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.gestures.GestureStabilizer
import com.gesturereply.ai.settings.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureStabilizerTest {

    private fun calibratedStabilizer(
        settings: UserSettings = UserSettings(
            pitchThresholdDeg = 12f,
            yawThresholdDeg = 15f,
            smileThreshold = 0.55f,
            confirmationHoldMs = 600L,
            gestureCooldownMs = 500L
        )
    ): GestureStabilizer {
        val stabilizer = GestureStabilizer(settings)
        // Feed 5 neutral frames
        for (i in 1..5) {
            val out = stabilizer.onFrame(i * 50L, 0f, 0f, 0.05f)
            if (i < 5) assertFalse(out.detectionState.isCalibrated)
            else assertTrue(out.detectionState.isCalibrated)
        }
        return stabilizer
    }

    @Test
    fun `head up emits PREVIOUS once and latches until neutral`() {
        val stabilizer = calibratedStabilizer()
        var out = stabilizer.onFrame(1000L, 25f, 0f, 0.05f)
        // Feed another high frame so EMA crosses threshold
        out = stabilizer.onFrame(1050L, 25f, 0f, 0.05f)
        assertEquals(GestureCommand.PREVIOUS, out.emittedCommand)

        // Holding head up must NOT re-trigger even after cooldown
        val heldOut = stabilizer.onFrame(2000L, 25f, 0f, 0.05f)
        assertNull(heldOut.emittedCommand)

        // Return to neutral to release latch, then tilt down for NEXT
        for (t in 2100L..2500L step 50L) {
            stabilizer.onFrame(t, 0f, 0f, 0.05f)
        }
        var downOut = stabilizer.onFrame(2800L, -25f, 0f, 0.05f)
        if (downOut.emittedCommand == null) {
            downOut = stabilizer.onFrame(2850L, -25f, 0f, 0.05f)
        }
        assertEquals(GestureCommand.NEXT, downOut.emittedCommand)
    }

    @Test
    fun `head left emits CANCEL`() {
        val stabilizer = calibratedStabilizer()
        stabilizer.onFrame(1000L, 0f, -30f, 0.05f)
        val out = stabilizer.onFrame(1050L, 0f, -30f, 0.05f)
        assertEquals(GestureCommand.CANCEL, out.emittedCommand)
    }

    @Test
    fun `sustained smile hold emits CONFIRM only after duration`() {
        val stabilizer = calibratedStabilizer()
        // Initial smile frames cross EMA threshold but haven't met 600ms hold
        val t1 = stabilizer.onFrame(1000L, 0f, 0f, 0.9f)
        val t2 = stabilizer.onFrame(1100L, 0f, 0f, 0.9f)
        assertNull(t1.emittedCommand)
        assertNull(t2.emittedCommand)

        val t3 = stabilizer.onFrame(1400L, 0f, 0f, 0.9f)
        assertNull(t3.emittedCommand)
        assertTrue(t3.detectionState.confirmHoldProgress > 0f)

        val t4 = stabilizer.onFrame(1800L, 0f, 0f, 0.9f)
        assertEquals(GestureCommand.CONFIRM, t4.emittedCommand)
        assertEquals(1f, t4.detectionState.confirmHoldProgress, 0.01f)
    }

    @Test
    fun `face loss clears pending smile hold`() {
        val stabilizer = calibratedStabilizer()
        stabilizer.onFrame(1000L, 0f, 0f, 0.9f)
        stabilizer.onFrame(1200L, 0f, 0f, 0.9f)
        val lost = stabilizer.onFaceLost(1700L, lowLightWarning = true)
        assertFalse(lost.detectionState.faceDetected)
        assertTrue(lost.detectionState.lowLightWarning)
        assertEquals(0f, lost.detectionState.confirmHoldProgress, 0.001f)
    }
}
