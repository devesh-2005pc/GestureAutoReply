package com.gesturereply.ai.replies

import kotlinx.coroutines.flow.StateFlow

data class ReplySelectionState(
    val replies: List<String>,
    val selectedIndex: Int = 0,
    val isAwaitingConfirmWindow: Boolean = false,
    val cancellationRemainingMs: Long = 0L,
    val pendingReplyText: String? = null,
    val lastStatusNote: String? = null
) {
    val currentReply: String
        get() = replies.getOrElse(selectedIndex) { "" }
}

/**
 * Contract for predefined reply navigation, confirmation, and cancellation.
 */
interface ReplySelectionCoordinator {
    val selectionState: StateFlow<ReplySelectionState>
    fun selectPrevious()
    fun selectNext()
    fun cancelSelection()
}
