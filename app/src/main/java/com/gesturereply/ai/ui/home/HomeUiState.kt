package com.gesturereply.ai.ui.home

import com.gesturereply.ai.data.ActivityEvent
import com.gesturereply.ai.data.AppOperationalStatus
import com.gesturereply.ai.data.AppPipelineState
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.LaptopConnectionStatus

data class HomeUiState(
    val appStatus: AppOperationalStatus = AppOperationalStatus.SETUP_REQUIRED,
    val pipelineState: AppPipelineState = AppPipelineState.CAMERA_INACTIVE,
    val cameraMode: CameraMode = CameraMode.PHONE_FRONT,
    val isGestureControlActive: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val notificationAccessGranted: Boolean = false,
    val postNotificationsGranted: Boolean = true,
    val laptopConnectionStatus: LaptopConnectionStatus = LaptopConnectionStatus.DISCONNECTED,
    val recentActivities: List<ActivityEvent> = emptyList(),
    val replyCountConfigured: Int = 5,
    val activeNotificationCount: Int = 0
) {
    val canStartGestureControl: Boolean
        get() = when (cameraMode) {
            CameraMode.PHONE_FRONT -> cameraPermissionGranted && notificationAccessGranted
            CameraMode.LAPTOP_WEBCAM -> notificationAccessGranted
        }
}
