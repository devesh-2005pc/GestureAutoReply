package com.gesturereply.ai.laptop

import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.data.LaptopConnectionStatus
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Local Wi-Fi WebSocket server receiving authenticated gesture commands
 * (NEXT, PREVIOUS, CONFIRM, CANCEL) from the Python laptop-controller.
 * Camera frames are never transmitted over the network.
 */
class LaptopWebSocketServer : LaptopGestureBridge {

    private val _connectionStatus = MutableStateFlow(LaptopConnectionStatus.DISCONNECTED)
    override val connectionStatus: StateFlow<LaptopConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    override val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _connectedClientLabel = MutableStateFlow<String?>(null)
    override val connectedClientLabel: StateFlow<String?> = _connectedClientLabel.asStateFlow()

    private val _incomingCommands = MutableSharedFlow<GestureCommand>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val incomingCommands: Flow<GestureCommand> = _incomingCommands.asSharedFlow()

    private var server: EmbeddedWsServer? = null
    private var expectedToken: String = ""

    @Synchronized
    override fun startListening(port: Int, authToken: String) {
        stopListening()
        expectedToken = authToken.trim()
        _lastError.value = null
        _connectedClientLabel.value = null
        _connectionStatus.value = LaptopConnectionStatus.LISTENING

        try {
            val wsServer = EmbeddedWsServer(InetSocketAddress(port))
            wsServer.isReuseAddr = true
            wsServer.connectionLostTimeout = 15
            wsServer.start()
            server = wsServer
        } catch (e: Exception) {
            _lastError.value = e.localizedMessage ?: "Failed to start WebSocket listener on port $port"
            _connectionStatus.value = LaptopConnectionStatus.ERROR
        }
    }

    @Synchronized
    override fun stopListening() {
        try {
            server?.stop(500)
        } catch (_: Exception) {
        } finally {
            server = null
            _connectedClientLabel.value = null
            _connectionStatus.value = LaptopConnectionStatus.DISCONNECTED
        }
    }

    fun getLocalWifiIpAddress(): String? {
        return runCatching {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return@runCatching addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    private inner class EmbeddedWsServer(address: InetSocketAddress) : WebSocketServer(address) {

        private val authenticatedSockets = ConcurrentHashMap<WebSocket, String>()

        override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
            // Require explicit AUTH frame before accepting gesture commands
        }

        override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
            authenticatedSockets.remove(conn)
            if (authenticatedSockets.isEmpty()) {
                _connectedClientLabel.value = null
                if (server != null) {
                    _connectionStatus.value = LaptopConnectionStatus.LISTENING
                }
            }
        }

        override fun onMessage(conn: WebSocket, message: String) {
            val json = runCatching { JSONObject(message) }.getOrNull()
            if (json == null) {
                conn.send(JSONObject().put("type", "ERROR").put("message", "Invalid JSON payload").toString())
                return
            }

            when (json.optString("type").uppercase()) {
                "AUTH" -> {
                    val token = json.optString("token").trim()
                    val deviceLabel = json.optString("device", "Laptop Controller").take(40)
                    if (expectedToken.isNotEmpty() && constantTimeEquals(token, expectedToken)) {
                        authenticatedSockets[conn] = deviceLabel
                        _connectedClientLabel.value = deviceLabel
                        _connectionStatus.value = LaptopConnectionStatus.CONNECTED
                        _lastError.value = null
                        conn.send(
                            JSONObject()
                                .put("type", "AUTH_OK")
                                .put("message", "Paired with GestureReply AI")
                                .toString()
                        )
                    } else {
                        conn.send(
                            JSONObject()
                                .put("type", "AUTH_ERROR")
                                .put("message", "Invalid pairing token")
                                .toString()
                        )
                        conn.close(1008, "Authentication failed")
                    }
                }

                "PING" -> {
                    conn.send(JSONObject().put("type", "PONG").toString())
                }

                "COMMAND" -> {
                    if (!authenticatedSockets.containsKey(conn)) {
                        conn.send(
                            JSONObject()
                                .put("type", "AUTH_ERROR")
                                .put("message", "Client not authenticated")
                                .toString()
                        )
                        conn.close(1008, "Unauthenticated")
                        return
                    }
                    val rawCmd = json.optString("command").uppercase()
                    val parsed = runCatching { GestureCommand.valueOf(rawCmd) }.getOrNull()
                    if (parsed != null) {
                        _incomingCommands.tryEmit(parsed)
                        conn.send(
                            JSONObject()
                                .put("type", "ACK")
                                .put("command", parsed.name)
                                .toString()
                        )
                    } else {
                        conn.send(
                            JSONObject()
                                .put("type", "ERROR")
                                .put("message", "Unsupported command: $rawCmd")
                                .toString()
                        )
                    }
                }
            }
        }

        override fun onError(conn: WebSocket?, ex: Exception) {
            _lastError.value = ex.localizedMessage ?: "WebSocket server error"
            if (conn == null) {
                _connectionStatus.value = LaptopConnectionStatus.ERROR
            }
        }

        override fun onStart() {
            _connectionStatus.value = LaptopConnectionStatus.LISTENING
        }
    }
}
