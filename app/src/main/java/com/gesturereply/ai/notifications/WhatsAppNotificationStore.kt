package com.gesturereply.ai.notifications

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe in-memory store for active WhatsApp notifications.
 * Handles updates, replacements, removals, multiple chats, and staleness checks.
 */
class WhatsAppNotificationStore(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : WhatsAppNotificationBridge {

    private val recordsByKey = ConcurrentHashMap<String, WhatsAppNotificationRecord>()
    private val submittedTokens = ConcurrentHashMap.newKeySet<String>()

    private val _activeSession = MutableStateFlow<ActiveNotificationSession?>(null)
    override val activeSession: StateFlow<ActiveNotificationSession?> = _activeSession.asStateFlow()

    private val _activeNotifications = MutableStateFlow<List<ActiveNotificationSession>>(emptyList())
    override val activeNotifications: StateFlow<List<ActiveNotificationSession>> =
        _activeNotifications.asStateFlow()

    @Volatile
    private var selectedNotificationKey: String? = null

    fun onNotificationPosted(record: WhatsAppNotificationRecord) {
        // Ignore pure group-summary shells if we already have an individual replyable child
        if (record.isGroupSummary && record.availability != ReplyAvailabilityStatus.AVAILABLE) {
            val hasReplyableChild = recordsByKey.values.any {
                !it.isGroupSummary && it.availability == ReplyAvailabilityStatus.AVAILABLE
            }
            if (hasReplyableChild) return
        }

        recordsByKey[record.notificationKey] = record
        recomputeFlows()
    }

    fun onNotificationRemoved(notificationKey: String): WhatsAppNotificationRecord? {
        val removed = recordsByKey.remove(notificationKey)
        if (selectedNotificationKey == notificationKey) {
            selectedNotificationKey = null
        }
        recomputeFlows()
        return removed
    }

    fun selectNotification(notificationKey: String) {
        if (recordsByKey.containsKey(notificationKey)) {
            selectedNotificationKey = notificationKey
            recomputeFlows()
        }
    }

    fun getRecordForDispatch(targetToken: String, nowMs: Long = clockMs()): WhatsAppNotificationRecord? {
        val record = recordsByKey.values.firstOrNull { it.targetToken == targetToken } ?: return null
        if (nowMs - record.timestampMs > MAX_NOTIFICATION_AGE_MS) {
            recordsByKey[record.notificationKey] = record.copy(
                availability = ReplyAvailabilityStatus.STALE
            )
            recomputeFlows()
            return recordsByKey[record.notificationKey]
        }
        return record
    }

    fun markSubmitted(targetToken: String) {
        submittedTokens.add(targetToken)
        recordsByKey.entries.firstOrNull { it.value.targetToken == targetToken }?.let { entry ->
            recordsByKey[entry.key] = entry.value.copy(
                availability = ReplyAvailabilityStatus.ALREADY_REPLIED
            )
        }
        recomputeFlows()
    }

    fun isAlreadySubmitted(targetToken: String): Boolean {
        return submittedTokens.contains(targetToken)
    }

    fun clearAll() {
        recordsByKey.clear()
        selectedNotificationKey = null
        recomputeFlows()
    }

    private fun recomputeFlows() {
        val now = clockMs()
        val ordered = recordsByKey.values
            .map { rec ->
                val effectiveAvailability = when {
                    submittedTokens.contains(rec.targetToken) -> ReplyAvailabilityStatus.ALREADY_REPLIED
                    now - rec.timestampMs > MAX_NOTIFICATION_AGE_MS -> ReplyAvailabilityStatus.STALE
                    else -> rec.availability
                }
                rec.copy(availability = effectiveAvailability)
            }
            .sortedByDescending { it.timestampMs }

        val sessions = ordered.map { rec ->
            ActiveNotificationSession(
                notificationKey = rec.notificationKey,
                targetToken = rec.targetToken,
                senderDisplay = rec.senderTitle,
                messagePreview = rec.messagePreview,
                isReplySupported = rec.availability == ReplyAvailabilityStatus.AVAILABLE,
                isGroupChat = rec.isGroupChat,
                receivedAtMs = rec.timestampMs,
                availability = rec.availability,
                pendingNotificationCount = ordered.size
            )
        }

        _activeNotifications.value = sessions

        val preferred = selectedNotificationKey?.let { key ->
            sessions.firstOrNull { it.notificationKey == key }
        } ?: sessions.firstOrNull { it.isReplySupported }
            ?: sessions.firstOrNull()

        _activeSession.value = preferred
    }

    private companion object {
        const val MAX_NOTIFICATION_AGE_MS = 30 * 60 * 1000L
    }
}
