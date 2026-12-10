package com.gesturereply.ai

import com.gesturereply.ai.gestures.HeadPoseMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class HeadPoseMathTest {

    @Test
    fun `identity matrix yields near zero angles`() {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        val pose = HeadPoseMath.extractEulerAngles(identity)
        assertNotNull(pose)
        assertEquals(0f, pose!!.pitchDeg, 0.01f)
        assertEquals(0f, pose.yawDeg, 0.01f)
        assertEquals(0f, pose.rollDeg, 0.01f)
    }

    @Test
    fun `rotation around X extracts expected pitch degrees`() {
        val theta = Math.toRadians(20.0)
        val c = cos(theta).toFloat()
        val s = sin(theta).toFloat()
        // Column-major R_x(theta): col0=(1,0,0,0), col1=(0,c,s,0), col2=(0,-s,c,0)
        val matrix = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, c, s, 0f,
            0f, -s, c, 0f,
            0f, 0f, 0f, 1f
        )
        val pose = HeadPoseMath.extractEulerAngles(matrix)!!
        assertEquals(20f, pose.pitchDeg, 0.1f)
    }

    @Test
    fun `short array returns null`() {
        assertNull(HeadPoseMath.extractEulerAngles(floatArrayOf(1f, 2f, 3f)))
    }

    @Test
    fun `extractSmileScore averages left and right smile blendshapes`() {
        val score = HeadPoseMath.extractSmileScore(
            mapOf("mouthSmileLeft" to 0.7f, "mouthSmileRight" to 0.5f)
        )
        assertEquals(0.6f, score, 0.001f)
    }
}
