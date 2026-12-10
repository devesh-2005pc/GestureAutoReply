package com.gesturereply.ai.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.DefaultReplies
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.settings.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val replies: List<String> = DefaultReplies.initialList
)

class SettingsViewModel(
    private val coordinator: GestureCoordinator
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        coordinator.currentSettings,
        coordinator.repository.predefinedReplies
    ) { settings, replies ->
        SettingsUiState(settings = settings, replies = replies)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun setCameraMode(mode: CameraMode) {
        viewModelScope.launch {
            coordinator.settingsDataStore.saveCameraMode(mode)
        }
    }

    fun updateThresholds(
        pitchDeg: Float = uiState.value.settings.pitchThresholdDeg,
        yawDeg: Float = uiState.value.settings.yawThresholdDeg,
        smileThreshold: Float = uiState.value.settings.smileThreshold,
        confirmHoldMs: Long = uiState.value.settings.confirmationHoldMs,
        cancelWindowMs: Long = uiState.value.settings.cancellationWindowMs,
        cooldownMs: Long = uiState.value.settings.gestureCooldownMs
    ) {
        viewModelScope.launch {
            coordinator.settingsDataStore.updateSettings {
                it.copy(
                    pitchThresholdDeg = pitchDeg,
                    yawThresholdDeg = yawDeg,
                    smileThreshold = smileThreshold,
                    confirmationHoldMs = confirmHoldMs,
                    cancellationWindowMs = cancelWindowMs,
                    gestureCooldownMs = cooldownMs
                )
            }
        }
    }

    fun addReply(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val updated = uiState.value.replies + cleaned
        viewModelScope.launch {
            coordinator.settingsDataStore.savePredefinedReplies(updated)
        }
    }

    fun editReply(index: Int, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return
        val current = uiState.value.replies.toMutableList()
        if (index !in current.indices) return
        current[index] = cleaned
        viewModelScope.launch {
            coordinator.settingsDataStore.savePredefinedReplies(current)
        }
    }

    fun deleteReply(index: Int) {
        val current = uiState.value.replies
        if (current.size <= 1 || index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        viewModelScope.launch {
            coordinator.settingsDataStore.savePredefinedReplies(updated)
        }
    }

    fun resetRepliesToDefault() {
        viewModelScope.launch {
            coordinator.settingsDataStore.savePredefinedReplies(DefaultReplies.initialList)
        }
    }

    fun setShowMessagePreview(show: Boolean) {
        viewModelScope.launch {
            coordinator.settingsDataStore.updateSettings {
                it.copy(showMessagePreviewOnScreen = show)
            }
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            coordinator.settingsDataStore.setOnboardingCompleted(false)
        }
    }

    class Factory(private val coordinator: GestureCoordinator) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(coordinator) as T
        }
    }
}
