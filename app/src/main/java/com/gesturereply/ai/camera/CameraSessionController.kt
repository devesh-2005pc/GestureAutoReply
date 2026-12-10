package com.gesturereply.ai.camera

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.StateFlow

enum class CameraSessionState {
    IDLE,
    INITIALIZING,
    RUNNING,
    PERMISSION_DENIED,
    ERROR
}

/**
 * Contract for CameraX front-camera lifecycle and frame delivery.
 */
interface CameraSessionController {
    val sessionState: StateFlow<CameraSessionState>
    val errorMessage: StateFlow<String?>
    fun start(lifecycleOwner: LifecycleOwner, previewView: PreviewView?)
    fun stop()
}
