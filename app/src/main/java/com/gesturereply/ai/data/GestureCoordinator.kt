package com.gesturereply.ai.data

import android.content.Context
import com.gesturereply.ai.camera.CameraSessionState
import com.gesturereply.ai.camera.CameraXSessionController
import com.gesturereply.ai.camera.GestureForegroundService
import com.gesturereply.ai.gestures.MediaPipeGestureEngine
import com.gesturereply.ai.laptop.LaptopWebSocketServer
import com.gesturereply.ai.notifications.ReplyAvailabilityStatus
import com.gesturereply.ai.notifications.ReplyDispatchResult
import com.gesturereply.ai.notifications.WhatsAppNotificationStore
import com.gesturereply.ai.notifications.WhatsAppReplyDispatcher
import com.gesturereply.ai.replies.ReplySelectionManager
import com.gesturereply.ai.settings.SettingsDataStore
import com.gesturereply.ai.settings.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Application-scoped coordinator wiring:
 * - DataStore settings & predefined replies
 * - CameraX + MediaPipe gesture stream & Laptop WebSocket commands
 * - ReplySelectionManager confirmation & cancellation window
 * - WhatsAppNotificationStore & WhatsAppReplyDispatcher
 */
class GestureCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    val repository: GestureReplyRepository,
    val settingsDataStore: SettingsDataStore,
    val notificationStore: WhatsAppNotificationStore,
    val replyDispatcher: WhatsAppReplyDispatcher,
    val gestureEngine: MediaPipeGestureEngine,
    val cameraController: CameraXSessionController,
    val laptopServer: LaptopWebSocketServer
) {
    val replyManager = ReplySelectionManager(scope)

    private val _currentSettings = MutableStateFlow(UserSettings())
    val currentSettings: StateFlow<UserSettings> = _currentSettings.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow<Boolean?>(null)
    val onboardingCompleted: StateFlow<Boolean?> = _onboardingCompleted.asStateFlow()

    @Volatile
    private var lastOutcomeAtMs: Long = 0L

    init {
        observeSettingsAndReplies()
        observeGestureCommands()
        observeLaptopStatus()
        observePipelineStates()
    }

    private fun observeSettingsAndReplies() {
        scope.launch {
            settingsDataStore.userSettings.collectLatest { settings ->
                if (settings.laptopAuthToken.isBlank()) {
                    settingsDataStore.regenerateLaptopToken()
                    return@collectLatest
                }
                _currentSettings.value = settings
                _onboardingCompleted.value = settings.onboardingCompleted
                repository.setCameraMode(settings.cameraMode)
                gestureEngine.updateSettings(settings)
            }
        }
        scope.launch {
            settingsDataStore.predefinedReplies.collectLatest { replies ->
                repository.setPredefinedReplies(replies)
                replyManager.updateReplies(replies)
            }
        }
    }

    private fun observeLaptopStatus() {
        scope.launch {
            laptopServer.connectionStatus.collectLatest { status ->
                repository.setLaptopConnectionStatus(status)
            }
        }
    }

    private fun observeGestureCommands() {
        scope.launch {
            merge(gestureEngine.commands, laptopServer.incomingCommands).collect { command ->
                if (!repository.isGestureControlActive.value) return@collect

                val settings = _currentSettings.value
                val session = notificationStore.activeSession.value

                when (command) {
                    GestureCommand.PREVIOUS, GestureCommand.NEXT -> {
                        replyManager.handleCommand(
                            command = command,
                            activeTargetToken = session?.targetToken,
                            cancellationWindowMs = settings.cancellationWindowMs,
                            onConfirmDispatch = {}
                        )
                        repository.setPipelineState(
                            AppPipelineState.REPLY_SELECTED,
                            "Selected: \"${replyManager.selectionState.value.currentReply}\""
                        )
                    }

                    GestureCommand.CANCEL -> {
                        replyManager.handleCommand(
                            command = command,
                            activeTargetToken = session?.targetToken,
                            cancellationWindowMs = settings.cancellationWindowMs,
                            onConfirmDispatch = {},
                            onCancelled = {
                                repository.recordActivity(
                                    ActivityEvent(
                                        id = UUID.randomUUID().toString(),
                                        timestampMs = System.currentTimeMillis(),
                                        type = ActivityEventType.SESSION_EVENT,
                                        summary = "Pending reply cancelled via head gesture"
                                    )
                                )
                                repository.setPipelineState(
                                    AppPipelineState.REPLY_SELECTED,
                                    "Reply cancelled."
                                )
                            }
                        )
                    }

                    GestureCommand.CONFIRM -> {
                        replyManager.handleCommand(
                            command = command,
                            activeTargetToken = session?.targetToken,
                            cancellationWindowMs = settings.cancellationWindowMs,
                            onConfirmDispatch = { replyText ->
                                dispatchConfirmedReply(replyText)
                            }
                        )
                    }
                }
            }
        }
    }

    fun dispatchConfirmedReply(replyText: String) {
        val activeSession = notificationStore.activeSession.value
        if (activeSession == null) {
            lastOutcomeAtMs = System.currentTimeMillis()
            repository.setPipelineState(
                AppPipelineState.WAITING_FOR_NOTIFICATION,
                "Reply \"$replyText\" selected, but no active WhatsApp notification is available."
            )
            return
        }

        when (val result = replyDispatcher.submitReply(activeSession.targetToken, replyText)) {
            is ReplyDispatchResult.Submitted -> {
                lastOutcomeAtMs = System.currentTimeMillis()
                replyManager.markTargetReplied(result.targetToken)
                repository.setPipelineState(
                    AppPipelineState.REPLY_SUBMITTED,
                    "Submitted \"$replyText\" to ${result.senderDisplay} via WhatsApp notification action."
                )
                repository.recordActivity(
                    ActivityEvent(
                        id = UUID.randomUUID().toString(),
                        timestampMs = result.submittedAtMs,
                        type = ActivityEventType.REPLY_SENT,
                        summary = "Reply submitted to ${result.senderDisplay} via RemoteInput"
                    )
                )
            }

            is ReplyDispatchResult.DuplicateBlocked -> {
                lastOutcomeAtMs = System.currentTimeMillis()
                repository.setPipelineState(AppPipelineState.REPLY_FAILED, result.reason)
            }

            is ReplyDispatchResult.Unavailable -> {
                lastOutcomeAtMs = System.currentTimeMillis()
                repository.setPipelineState(AppPipelineState.REPLY_UNAVAILABLE, result.reason)
                repository.recordActivity(
                    ActivityEvent(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        type = ActivityEventType.UNSUPPORTED_NOTIFICATION,
                        summary = "${activeSession.senderDisplay}: ${result.reason}"
                    )
                )
            }

            is ReplyDispatchResult.Failed -> {
                lastOutcomeAtMs = System.currentTimeMillis()
                repository.setPipelineState(AppPipelineState.REPLY_FAILED, result.reason)
                repository.recordActivity(
                    ActivityEvent(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        type = ActivityEventType.REPLY_FAILED,
                        summary = "${activeSession.senderDisplay}: ${result.reason}"
                    )
                )
            }
        }
    }

    private fun observePipelineStates() {
        scope.launch {
            combine(
                repository.isGestureControlActive,
                cameraController.sessionState,
                gestureEngine.state,
                notificationStore.activeSession,
                replyManager.selectionState
            ) { active, camState, gestureState, notifSession, replyState ->
                if (!active) {
                    return@combine AppPipelineState.CAMERA_INACTIVE
                }

                if (replyState.isAwaitingConfirmWindow) {
                    return@combine AppPipelineState.WAITING_FOR_CONFIRMATION
                }

                // Preserve recent reply outcome banner briefly (4 seconds) unless a newer notification arrives
                if (System.currentTimeMillis() - lastOutcomeAtMs < 4000L &&
                    (repository.pipelineState.value == AppPipelineState.REPLY_SUBMITTED ||
                        repository.pipelineState.value == AppPipelineState.REPLY_FAILED)
                ) {
                    return@combine repository.pipelineState.value
                }

                if (notifSession != null) {
                    return@combine when (notifSession.availability) {
                        ReplyAvailabilityStatus.AVAILABLE -> AppPipelineState.REPLY_AVAILABLE
                        ReplyAvailabilityStatus.UNAVAILABLE,
                        ReplyAvailabilityStatus.STALE -> AppPipelineState.REPLY_UNAVAILABLE
                        ReplyAvailabilityStatus.ALREADY_REPLIED -> AppPipelineState.REPLY_SUBMITTED
                    }
                }

                if (gestureState.faceDetected) {
                    return@combine AppPipelineState.FACE_DETECTED
                }

                if (camState == CameraSessionState.RUNNING ||
                    laptopServer.connectionStatus.value == LaptopConnectionStatus.CONNECTED
                ) {
                    AppPipelineState.CAMERA_ACTIVE
                } else {
                    AppPipelineState.WAITING_FOR_NOTIFICATION
                }
            }.collectLatest { derived ->
                repository.setPipelineState(derived)
            }
        }
    }

    fun startSession() {
        val mode = _currentSettings.value.cameraMode
        repository.setGestureControlActive(true)
        repository.clearFeedback()
        if (mode == CameraMode.LAPTOP_WEBCAM &&
            laptopServer.connectionStatus.value == LaptopConnectionStatus.DISCONNECTED
        ) {
            laptopServer.startListening(
                port = _currentSettings.value.laptopPort,
                authToken = _currentSettings.value.laptopAuthToken
            )
        }
        runCatching {
            GestureForegroundService.start(appContext, mode)
        }
        repository.recordActivity(
            ActivityEvent(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                type = ActivityEventType.SESSION_EVENT,
                summary = "Gesture control started (${mode.displayName})"
            )
        )
    }

    fun stopSession() {
        replyManager.cancelSelection()
        cameraController.stop()
        repository.setGestureControlActive(false)
        repository.clearFeedback()
        runCatching {
            GestureForegroundService.stop(appContext)
        }
        repository.recordActivity(
            ActivityEvent(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                type = ActivityEventType.SESSION_EVENT,
                summary = "Gesture control stopped"
            )
        )
    }
}
