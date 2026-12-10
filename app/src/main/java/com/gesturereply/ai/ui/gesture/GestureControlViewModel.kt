package com.gesturereply.ai.ui.gesture

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gesturereply.ai.camera.CameraSessionState
import com.gesturereply.ai.data.AppPipelineState
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.data.LaptopConnectionStatus
import com.gesturereply.ai.gestures.GestureDetectionState
import com.gesturereply.ai.notifications.ActiveNotificationSession
import com.gesturereply.ai.replies.ReplySelectionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class GestureControlUiState(
    val isSessionActive: Boolean = false,
    val cameraMode: CameraMode = CameraMode.PHONE_FRONT,
    val cameraSessionState: CameraSessionState = CameraSessionState.IDLE,
    val cameraError: String? = null,
    val detectionState: GestureDetectionState = GestureDetectionState(),
    val replyState: ReplySelectionState = ReplySelectionState(emptyList()),
    val activeNotification: ActiveNotificationSession? = null,
    val activeNotifications: List<ActiveNotificationSession> = emptyList(),
    val pipelineState: AppPipelineState = AppPipelineState.CAMERA_INACTIVE,
    val feedbackMessage: String? = null,
    val laptopStatus: LaptopConnectionStatus = LaptopConnectionStatus.DISCONNECTED,
    val showMessagePreview: Boolean = true
)

class GestureControlViewModel(
    private val coordinator: GestureCoordinator
) : ViewModel() {

    val uiState: StateFlow<GestureControlUiState> = combine(
        coordinator.repository.isGestureControlActive,
        coordinator.repository.cameraMode,
        coordinator.cameraController.sessionState,
        coordinator.cameraController.errorMessage,
        coordinator.gestureEngine.state,
        coordinator.replyManager.selectionState,
        coordinator.notificationStore.activeSession,
        coordinator.notificationStore.activeNotifications,
        coordinator.repository.pipelineState,
        coordinator.repository.statusFeedbackMessage,
        coordinator.repository.laptopConnectionStatus,
        coordinator.currentSettings
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val settings = values[11] as com.gesturereply.ai.settings.UserSettings
        @Suppress("UNCHECKED_CAST")
        GestureControlUiState(
            isSessionActive = values[0] as Boolean,
            cameraMode = values[1] as CameraMode,
            cameraSessionState = values[2] as CameraSessionState,
            cameraError = values[3] as String?,
            detectionState = values[4] as GestureDetectionState,
            replyState = values[5] as ReplySelectionState,
            activeNotification = values[6] as ActiveNotificationSession?,
            activeNotifications = values[7] as List<ActiveNotificationSession>,
            pipelineState = values[8] as AppPipelineState,
            feedbackMessage = values[9] as String?,
            laptopStatus = values[10] as LaptopConnectionStatus,
            showMessagePreview = settings.showMessagePreviewOnScreen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GestureControlUiState()
    )

    fun startSession() = coordinator.startSession()

    fun stopSession() = coordinator.stopSession()

    fun bindCameraIfActive(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (coordinator.repository.isGestureControlActive.value &&
            coordinator.repository.cameraMode.value == CameraMode.PHONE_FRONT
        ) {
            coordinator.cameraController.start(lifecycleOwner, previewView)
        }
    }

    fun releaseCameraForPause() {
        coordinator.cameraController.stop()
    }

    fun recalibrateNeutralPose() {
        coordinator.gestureEngine.recalibrateNeutralPose()
    }

    fun selectPreviousReply() = coordinator.replyManager.selectPrevious()

    fun selectNextReply() = coordinator.replyManager.selectNext()

    fun cancelPendingReply() = coordinator.replyManager.cancelSelection()

    fun selectNotification(notificationKey: String) {
        coordinator.notificationStore.selectNotification(notificationKey)
    }

    class Factory(private val coordinator: GestureCoordinator) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GestureControlViewModel(coordinator) as T
        }
    }
}
