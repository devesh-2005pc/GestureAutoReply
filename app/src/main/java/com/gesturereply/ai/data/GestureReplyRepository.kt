package com.gesturereply.ai.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Central reactive state store shared across feature modules.
 */
class GestureReplyRepository {

    private val _cameraMode = MutableStateFlow(CameraMode.PHONE_FRONT)
    val cameraMode: StateFlow<CameraMode> = _cameraMode.asStateFlow()

    private val _isGestureControlActive = MutableStateFlow(false)
    val isGestureControlActive: StateFlow<Boolean> = _isGestureControlActive.asStateFlow()

    private val _laptopConnectionStatus = MutableStateFlow(LaptopConnectionStatus.DISCONNECTED)
    val laptopConnectionStatus: StateFlow<LaptopConnectionStatus> = _laptopConnectionStatus.asStateFlow()

    private val _predefinedReplies = MutableStateFlow(DefaultReplies.initialList)
    val predefinedReplies: StateFlow<List<String>> = _predefinedReplies.asStateFlow()

    private val _recentActivities = MutableStateFlow<List<ActivityEvent>>(emptyList())
    val recentActivities: StateFlow<List<ActivityEvent>> = _recentActivities.asStateFlow()

    private val _pipelineState = MutableStateFlow(AppPipelineState.CAMERA_INACTIVE)
    val pipelineState: StateFlow<AppPipelineState> = _pipelineState.asStateFlow()

    private val _statusFeedbackMessage = MutableStateFlow<String?>(null)
    val statusFeedbackMessage: StateFlow<String?> = _statusFeedbackMessage.asStateFlow()

    fun setCameraMode(mode: CameraMode) {
        _cameraMode.value = mode
    }

    fun setGestureControlActive(active: Boolean) {
        _isGestureControlActive.value = active
        if (!active) {
            _pipelineState.value = AppPipelineState.CAMERA_INACTIVE
        }
    }

    fun setLaptopConnectionStatus(status: LaptopConnectionStatus) {
        _laptopConnectionStatus.value = status
    }

    fun setPredefinedReplies(replies: List<String>) {
        if (replies.isNotEmpty()) {
            _predefinedReplies.value = replies
        }
    }

    fun setPipelineState(state: AppPipelineState, feedback: String? = null) {
        _pipelineState.value = state
        if (feedback != null) {
            _statusFeedbackMessage.value = feedback
        }
    }

    fun clearFeedback() {
        _statusFeedbackMessage.value = null
    }

    fun recordActivity(event: ActivityEvent) {
        _recentActivities.update { current ->
            (listOf(event) + current).take(50)
        }
    }

    fun clearActivityHistory() {
        _recentActivities.value = emptyList()
    }
}
