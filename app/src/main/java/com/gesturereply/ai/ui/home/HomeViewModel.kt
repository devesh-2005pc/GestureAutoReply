package com.gesturereply.ai.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gesturereply.ai.data.ActivityEvent
import com.gesturereply.ai.data.AppOperationalStatus
import com.gesturereply.ai.data.AppPipelineState
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.data.LaptopConnectionStatus
import com.gesturereply.ai.notifications.ActiveNotificationSession
import com.gesturereply.ai.utils.PermissionHelper
import com.gesturereply.ai.utils.PermissionSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    private val coordinator: GestureCoordinator
) : ViewModel() {

    private val repository = coordinator.repository
    private val permissionSnapshot = MutableStateFlow(
        PermissionSnapshot(
            cameraGranted = false,
            notificationAccessGranted = false,
            postNotificationsGranted = true
        )
    )

    val uiState: StateFlow<HomeUiState> = combine(
        permissionSnapshot,
        repository.cameraMode,
        repository.isGestureControlActive,
        repository.laptopConnectionStatus,
        repository.recentActivities,
        repository.predefinedReplies,
        repository.pipelineState,
        coordinator.notificationStore.activeNotifications
    ) { values ->
        val perms = values[0] as PermissionSnapshot
        val mode = values[1] as CameraMode
        val active = values[2] as Boolean
        val laptopStatus = values[3] as LaptopConnectionStatus
        @Suppress("UNCHECKED_CAST")
        val activities = values[4] as List<ActivityEvent>
        @Suppress("UNCHECKED_CAST")
        val replies = values[5] as List<String>
        val pipeline = values[6] as AppPipelineState
        @Suppress("UNCHECKED_CAST")
        val notifs = values[7] as List<ActiveNotificationSession>

        val hasRequiredInputAccess = when (mode) {
            CameraMode.PHONE_FRONT -> perms.cameraGranted && perms.notificationAccessGranted
            CameraMode.LAPTOP_WEBCAM -> perms.notificationAccessGranted
        }

        val status = when {
            active -> AppOperationalStatus.ACTIVE
            !hasRequiredInputAccess -> AppOperationalStatus.SETUP_REQUIRED
            else -> AppOperationalStatus.READY
        }

        HomeUiState(
            appStatus = status,
            pipelineState = pipeline,
            cameraMode = mode,
            isGestureControlActive = active,
            cameraPermissionGranted = perms.cameraGranted,
            notificationAccessGranted = perms.notificationAccessGranted,
            postNotificationsGranted = perms.postNotificationsGranted,
            laptopConnectionStatus = laptopStatus,
            recentActivities = activities.take(3),
            replyCountConfigured = replies.size,
            activeNotificationCount = notifs.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun refreshPermissions(context: Context) {
        permissionSnapshot.value = PermissionHelper.checkPermissions(context)
    }

    fun selectCameraMode(mode: CameraMode) {
        viewModelScope.launch {
            coordinator.settingsDataStore.saveCameraMode(mode)
        }
    }

    fun toggleGestureControlSession() {
        if (repository.isGestureControlActive.value) {
            coordinator.stopSession()
        } else {
            coordinator.startSession()
        }
    }

    class Factory(private val coordinator: GestureCoordinator) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(coordinator) as T
        }
    }
}
