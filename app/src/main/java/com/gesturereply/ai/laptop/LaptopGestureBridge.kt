package com.gesturereply.ai.laptop

import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.data.LaptopConnectionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for authenticated local Wi-Fi WebSocket gesture command receiver.
 */
interface LaptopGestureBridge {
    val connectionStatus: StateFlow<LaptopConnectionStatus>
    val incomingCommands: Flow<GestureCommand>
    val lastError: StateFlow<String?>
    val connectedClientLabel: StateFlow<String?>
    fun startListening(port: Int, authToken: String)
    fun stopListening()
}
