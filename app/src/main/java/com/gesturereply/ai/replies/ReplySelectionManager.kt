package com.gesturereply.ai.replies

import com.gesturereply.ai.data.DefaultReplies
import com.gesturereply.ai.data.GestureCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates gesture commands with predefined reply navigation,
 * deliberate confirmation countdown, cancellation window, and duplicate-send protection.
 */
class ReplySelectionManager(
    private val scope: CoroutineScope,
    initialReplies: List<String> = DefaultReplies.initialList
) : ReplySelectionCoordinator {

    private val _selectionState = MutableStateFlow(
        ReplySelectionState(replies = initialReplies.ifEmpty { DefaultReplies.initialList })
    )
    override val selectionState: StateFlow<ReplySelectionState> = _selectionState.asStateFlow()

    private var confirmationJob: Job? = null
    private val sentNotificationTokens = mutableSetOf<String>()

    fun updateReplies(newReplies: List<String>) {
        val sanitized = newReplies.map { it.trim() }.filter { it.isNotEmpty() }
        if (sanitized.isEmpty()) return

        _selectionState.update { current ->
            val clampedIndex = current.selectedIndex.coerceIn(0, sanitized.lastIndex)
            current.copy(
                replies = sanitized,
                selectedIndex = clampedIndex
            )
        }
    }

    fun handleCommand(
        command: GestureCommand,
        activeTargetToken: String?,
        cancellationWindowMs: Long,
        onConfirmDispatch: (replyText: String) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        when (command) {
            GestureCommand.PREVIOUS -> selectPrevious()
            GestureCommand.NEXT -> selectNext()
            GestureCommand.CANCEL -> {
                val wasPending = _selectionState.value.isAwaitingConfirmWindow
                cancelSelection()
                if (wasPending) {
                    onCancelled()
                }
            }
            GestureCommand.CONFIRM -> triggerConfirmation(
                activeTargetToken = activeTargetToken,
                cancellationWindowMs = cancellationWindowMs,
                onConfirmDispatch = onConfirmDispatch
            )
        }
    }

    override fun selectPrevious() {
        val state = _selectionState.value
        if (state.isAwaitingConfirmWindow || state.replies.isEmpty()) return
        val prevIndex = if (state.selectedIndex <= 0) state.replies.lastIndex else state.selectedIndex - 1
        _selectionState.value = state.copy(
            selectedIndex = prevIndex,
            lastStatusNote = "Selected reply ${prevIndex + 1} of ${state.replies.size}"
        )
    }

    override fun selectNext() {
        val state = _selectionState.value
        if (state.isAwaitingConfirmWindow || state.replies.isEmpty()) return
        val nextIndex = (state.selectedIndex + 1) % state.replies.size
        _selectionState.value = state.copy(
            selectedIndex = nextIndex,
            lastStatusNote = "Selected reply ${nextIndex + 1} of ${state.replies.size}"
        )
    }

    fun triggerConfirmation(
        activeTargetToken: String?,
        cancellationWindowMs: Long,
        onConfirmDispatch: (replyText: String) -> Unit
    ) {
        val current = _selectionState.value
        if (current.isAwaitingConfirmWindow) {
            // Prevent repeated confirmation while countdown is already active
            return
        }

        if (activeTargetToken != null && sentNotificationTokens.contains(activeTargetToken)) {
            _selectionState.value = current.copy(
                lastStatusNote = "Duplicate reply blocked: already submitted for this notification."
            )
            return
        }

        val replyToSend = current.currentReply
        if (replyToSend.isBlank()) return

        confirmationJob?.cancel()
        val windowMs = cancellationWindowMs.coerceAtLeast(0L)

        if (windowMs == 0L) {
            if (activeTargetToken != null) {
                sentNotificationTokens.add(activeTargetToken)
            }
            _selectionState.value = current.copy(
                isAwaitingConfirmWindow = false,
                cancellationRemainingMs = 0L,
                pendingReplyText = null,
                lastStatusNote = "Confirmed \"$replyToSend\""
            )
            onConfirmDispatch(replyToSend)
            return
        }

        confirmationJob = scope.launch {
            var remaining = windowMs
            _selectionState.update {
                it.copy(
                    isAwaitingConfirmWindow = true,
                    cancellationRemainingMs = remaining,
                    pendingReplyText = replyToSend,
                    lastStatusNote = "Sending \"$replyToSend\" — turn head left to cancel"
                )
            }

            val tickMs = 100L
            while (remaining > 0L) {
                delay(tickMs)
                remaining = (remaining - tickMs).coerceAtLeast(0L)
                _selectionState.update {
                    it.copy(cancellationRemainingMs = remaining)
                }
            }

            if (activeTargetToken != null) {
                sentNotificationTokens.add(activeTargetToken)
            }
            _selectionState.update {
                it.copy(
                    isAwaitingConfirmWindow = false,
                    cancellationRemainingMs = 0L,
                    pendingReplyText = null,
                    lastStatusNote = "Confirmed \"$replyToSend\""
                )
            }
            onConfirmDispatch(replyToSend)
        }
    }

    fun markTargetReplied(targetToken: String) {
        sentNotificationTokens.add(targetToken)
    }

    fun clearTargetLock(targetToken: String) {
        sentNotificationTokens.remove(targetToken)
    }

    override fun cancelSelection() {
        confirmationJob?.cancel()
        confirmationJob = null
        _selectionState.update {
            it.copy(
                isAwaitingConfirmWindow = false,
                cancellationRemainingMs = 0L,
                pendingReplyText = null,
                lastStatusNote = "Reply operation cancelled"
            )
        }
    }
}
