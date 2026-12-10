package com.gesturereply.ai.notifications

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * Submits a confirmed predefined reply using the WhatsApp notification's
 * RemoteInput and PendingIntent without simulating guaranteed delivery.
 */
class WhatsAppReplyDispatcher(
    private val context: Context,
    private val store: WhatsAppNotificationStore
) {
    fun submitReply(targetToken: String, replyText: String): ReplyDispatchResult {
        val trimmed = replyText.trim()
        if (trimmed.isEmpty()) {
            return ReplyDispatchResult.Failed("Cannot send an empty reply.")
        }

        if (store.isAlreadySubmitted(targetToken)) {
            return ReplyDispatchResult.DuplicateBlocked(
                "A reply was already submitted for this notification."
            )
        }

        val record = store.getRecordForDispatch(targetToken)
            ?: return ReplyDispatchResult.Unavailable(
                "Notification is no longer active or was dismissed."
            )

        if (record.availability == ReplyAvailabilityStatus.STALE) {
            return ReplyDispatchResult.Unavailable(
                "Notification expired before confirmation. Please reply manually in WhatsApp."
            )
        }

        val action = record.replyAction
        val remoteInput = record.remoteInput
        if (action == null || remoteInput == null ||
            record.availability != ReplyAvailabilityStatus.AVAILABLE
        ) {
            return ReplyDispatchResult.Unavailable(
                "This WhatsApp notification does not expose a direct RemoteInput reply action."
            )
        }

        return try {
            val resultsBundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, trimmed)
            }
            val fillInIntent = Intent()
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillInIntent, resultsBundle)
            RemoteInput.setResultsSource(fillInIntent, RemoteInput.SOURCE_FREE_FORM_INPUT)

            action.actionIntent.send(context, 0, fillInIntent)
            store.markSubmitted(targetToken)

            ReplyDispatchResult.Submitted(
                targetToken = targetToken,
                senderDisplay = record.senderTitle,
                replyText = trimmed,
                submittedAtMs = System.currentTimeMillis()
            )
        } catch (e: PendingIntent.CanceledException) {
            ReplyDispatchResult.Unavailable(
                "WhatsApp cancelled or replaced the reply action before sending."
            )
        } catch (e: SecurityException) {
            ReplyDispatchResult.Failed(
                "Permission error invoking WhatsApp reply action: ${e.localizedMessage}"
            )
        } catch (e: Exception) {
            ReplyDispatchResult.Failed(
                "Failed to submit reply via RemoteInput: ${e.localizedMessage ?: "Unknown error"}"
            )
        }
    }
}
