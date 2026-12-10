package com.gesturereply.ai.settings

import com.gesturereply.ai.data.CameraMode

data class UserSettings(
    val cameraMode: CameraMode = CameraMode.PHONE_FRONT,
    val confirmationHoldMs: Long = 900L,
    val cancellationWindowMs: Long = 1500L,
    val pitchThresholdDeg: Float = 14f,
    val yawThresholdDeg: Float = 18f,
    val smileThreshold: Float = 0.55f,
    val gestureCooldownMs: Long = 750L,
    val laptopPort: Int = 8765,
    val laptopAuthToken: String = "",
    val storeMessagePreviewInMemoryOnly: Boolean = true,
    val showMessagePreviewOnScreen: Boolean = true,
    val onboardingCompleted: Boolean = false
)
