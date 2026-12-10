package com.gesturereply.ai.ui.laptop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.GestureCoordinator
import com.gesturereply.ai.data.LaptopConnectionStatus
import com.gesturereply.ai.settings.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LaptopConnectionUiState(
    val status: LaptopConnectionStatus = LaptopConnectionStatus.DISCONNECTED,
    val localIpAddress: String? = null,
    val port: Int = 8765,
    val authToken: String = "",
    val connectedClient: String? = null,
    val errorMessage: String? = null,
    val cameraMode: CameraMode = CameraMode.PHONE_FRONT
)

class LaptopConnectionViewModel(
    private val coordinator: GestureCoordinator
) : ViewModel() {

    private val localIp = MutableStateFlow(coordinator.laptopServer.getLocalWifiIpAddress())

    val uiState: StateFlow<LaptopConnectionUiState> = combine(
        coordinator.laptopServer.connectionStatus,
        coordinator.laptopServer.connectedClientLabel,
        coordinator.laptopServer.lastError,
        coordinator.currentSettings,
        localIp
    ) { status, client, error, settings, ip ->
        LaptopConnectionUiState(
            status = status,
            localIpAddress = ip,
            port = settings.laptopPort,
            authToken = settings.laptopAuthToken,
            connectedClient = client,
            errorMessage = error,
            cameraMode = settings.cameraMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LaptopConnectionUiState()
    )

    fun refreshLocalIp() {
        localIp.value = coordinator.laptopServer.getLocalWifiIpAddress()
    }

    fun toggleServer() {
        refreshLocalIp()
        val currentStatus = coordinator.laptopServer.connectionStatus.value
        if (currentStatus == LaptopConnectionStatus.DISCONNECTED ||
            currentStatus == LaptopConnectionStatus.ERROR
        ) {
            val settings: UserSettings = coordinator.currentSettings.value
            viewModelScope.launch {
                val activeToken = settings.laptopAuthToken.ifBlank {
                    coordinator.settingsDataStore.regenerateLaptopToken()
                }
                coordinator.settingsDataStore.saveCameraMode(CameraMode.LAPTOP_WEBCAM)
                coordinator.laptopServer.startListening(
                    port = settings.laptopPort,
                    authToken = activeToken
                )
                if (!coordinator.repository.isGestureControlActive.value) {
                    coordinator.startSession()
                }
            }
        } else {
            coordinator.laptopServer.stopListening()
        }
    }

    fun regenerateToken() {
        viewModelScope.launch {
            val newToken = coordinator.settingsDataStore.regenerateLaptopToken()
            if (coordinator.laptopServer.connectionStatus.value != LaptopConnectionStatus.DISCONNECTED) {
                coordinator.laptopServer.startListening(
                    port = coordinator.currentSettings.value.laptopPort,
                    authToken = newToken
                )
            }
        }
    }

    fun updatePort(newPort: Int) {
        if (newPort !in 1024..65535) return
        viewModelScope.launch {
            coordinator.settingsDataStore.updateSettings { it.copy(laptopPort = newPort) }
        }
    }

    class Factory(private val coordinator: GestureCoordinator) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LaptopConnectionViewModel(coordinator) as T
        }
    }
}
