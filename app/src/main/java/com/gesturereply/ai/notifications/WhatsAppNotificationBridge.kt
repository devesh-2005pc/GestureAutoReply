package com.gesturereply.ai.notifications

import android.app.Notification
import android.app.RemoteInput
import kotlinx.coroutines.flow.StateFlow

enum class ReplyAvailabilityStatus(val label: String) {
    AVAILABLE("Reply action available"),
    UNAVAILABLE("Reply action unavailable"),
    STALE("Notification expired"),
    ALREADY_REPLIED("Reply already submitted")
}

/**
 * Pure metadata model representing an active WhatsApp notification.
 * Live Android Action/RemoteInput references are kept strictly in memory.
 */
data class WhatsAppNotificationRecord(
    val notificationKey: String,
    val packageName: String,
    val senderTitle: String,
    val messagePreview: String?,
    val timestampMs: Long,
    val isGroupChat: Boolean,
    val isGroupSummary: Boolean,
    val replyAction: Notification.Action?,
    val remoteInput: RemoteInput?,
    val availability: ReplyAvailabilityStatus
) {
    val targetToken: String
        get() = "$notificationKey#$timestampMs"
}

/**
 * UI-safe snapshot of the currently targeted WhatsApp notification.
 */
data class ActiveNotificationSession(
    val notificationKey: String,
    val targetToken: String,
    val senderDisplay: String,
    val messagePreview: String?,
    val isReplySupported: Boolean,
    val isGroupChat: Boolean,
    val receivedAtMs: Long,
    val availability: ReplyAvailabilityStatus,
    val pendingNotificationCount: Int = 1
)

sealed interface ReplyDispatchResult {
    data class Submitted(
        val targetToken: String,
        val senderDisplay: String,
        val replyText: String,
        val submittedAtMs: Long
    ) : ReplyDispatchResult

    data class Unavailable(val reason: String) : ReplyDispatchResult
    data class DuplicateBlocked(val reason: String) : ReplyDispatchResult
    data class Failed(val reason: String) : ReplyDispatchResult
}

/**
 * Contract for NotificationListenerService state & RemoteInput dispatch.
 */
interface WhatsAppNotificationBridge {
    val activeSession: StateFlow<ActiveNotificationSession?>
    val activeNotifications: StateFlow<List<ActiveNotificationSession>>
}
