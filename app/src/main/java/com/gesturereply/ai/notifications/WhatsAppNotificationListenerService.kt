package com.gesturereply.ai.notifications

import android.app.Notification
import android.app.RemoteInput
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.gesturereply.ai.GestureReplyApp
import com.gesturereply.ai.data.ActivityEvent
import com.gesturereply.ai.data.ActivityEventType
import java.util.UUID

/**
 * Inspects WhatsApp (com.whatsapp) notifications, extracts sender/preview/RemoteInput
 * metadata without persisting private message text, and tracks notification lifecycle.
 */
class WhatsAppNotificationListenerService : NotificationListenerService() {

    private val appOrNull: GestureReplyApp?
        get() = application as? GestureReplyApp

    override fun onListenerConnected() {
        super.onListenerConnected()
        val app = appOrNull ?: return
        // Seed currently visible WhatsApp notifications when listener connects
        val current = runCatching { activeNotifications }.getOrNull() ?: return
        current.filter { it.packageName == WHATSAPP_PACKAGE }.forEach { sbn ->
            processIncomingNotification(sbn, app, recordActivity = false)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != WHATSAPP_PACKAGE) return
        val app = appOrNull ?: return
        processIncomingNotification(sbn, app, recordActivity = true)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != WHATSAPP_PACKAGE) return
        val app = appOrNull ?: return
        val removed = app.notificationStore.onNotificationRemoved(sbn.key)
        if (removed != null && app.notificationStore.isAlreadySubmitted(removed.targetToken)) {
            app.repository.recordActivity(
                ActivityEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    type = ActivityEventType.SESSION_EVENT,
                    summary = "Notification cleared after reply submission (${removed.senderTitle})"
                )
            )
        }
    }

    private fun processIncomingNotification(
        sbn: StatusBarNotification,
        app: GestureReplyApp,
        recordActivity: Boolean
    ) {
        val notification = sbn.notification ?: return
        val extras = notification.extras

        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val isGroupChat = !conversationTitle.isNullOrBlank()

        val senderDisplay = when {
            !conversationTitle.isNullOrBlank() && !title.isNullOrBlank() -> "$conversationTitle • $title"
            !title.isNullOrBlank() -> title
            else -> "WhatsApp Message"
        }

        val (replyAction, remoteInput) = findReplyAction(notification)
        val availability = if (replyAction != null && remoteInput != null) {
            ReplyAvailabilityStatus.AVAILABLE
        } else {
            ReplyAvailabilityStatus.UNAVAILABLE
        }

        // Skip non-replyable group summary headers so individual message notifications take priority
        if (isGroupSummary && availability == ReplyAvailabilityStatus.UNAVAILABLE) {
            return
        }

        val record = WhatsAppNotificationRecord(
            notificationKey = sbn.key,
            packageName = sbn.packageName,
            senderTitle = senderDisplay,
            messagePreview = text,
            timestampMs = sbn.postTime,
            isGroupChat = isGroupChat,
            isGroupSummary = isGroupSummary,
            replyAction = replyAction,
            remoteInput = remoteInput,
            availability = availability
        )

        app.notificationStore.onNotificationPosted(record)

        if (recordActivity) {
            val eventType = if (availability == ReplyAvailabilityStatus.AVAILABLE) {
                ActivityEventType.NOTIFICATION_DETECTED
            } else {
                ActivityEventType.UNSUPPORTED_NOTIFICATION
            }
            val summary = if (availability == ReplyAvailabilityStatus.AVAILABLE) {
                "WhatsApp notification from $senderDisplay (reply action ready)"
            } else {
                "WhatsApp notification from $senderDisplay (no direct reply action)"
            }
            app.repository.recordActivity(
                ActivityEvent(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    type = eventType,
                    summary = summary
                )
            )
        }
    }

    private fun findReplyAction(notification: Notification): Pair<Notification.Action?, RemoteInput?> {
        val actions = notification.actions ?: return null to null

        // First pass: look for an explicit reply action with RemoteInput
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val directInput = inputs.firstOrNull { it.allowFreeFormInput } ?: inputs.firstOrNull()
            if (directInput != null) {
                val actionTitle = action.title?.toString()?.lowercase().orEmpty()
                if (actionTitle.contains("reply") ||
                    action.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY
                ) {
                    return action to directInput
                }
            }
        }

        // Second pass: accept any action exposing a usable RemoteInput
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val input = inputs.firstOrNull { it.allowFreeFormInput } ?: inputs.firstOrNull()
            if (input != null) {
                return action to input
            }
        }

        return null to null
    }

    companion object {
        const val WHATSAPP_PACKAGE = "com.whatsapp"
    }
}
