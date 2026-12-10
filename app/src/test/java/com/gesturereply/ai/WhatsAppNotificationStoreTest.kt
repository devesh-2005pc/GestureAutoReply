package com.gesturereply.ai

import com.gesturereply.ai.notifications.ActiveNotificationSession
import com.gesturereply.ai.notifications.ReplyAvailabilityStatus
import com.gesturereply.ai.notifications.WhatsAppNotificationRecord
import com.gesturereply.ai.notifications.WhatsAppNotificationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppNotificationStoreTest {

    private fun makeRecord(
        key: String,
        sender: String,
        timestampMs: Long,
        availability: ReplyAvailabilityStatus = ReplyAvailabilityStatus.AVAILABLE,
        isGroupSummary: Boolean = false
    ) = WhatsAppNotificationRecord(
        notificationKey = key,
        packageName = "com.whatsapp",
        senderTitle = sender,
        messagePreview = "Preview",
        timestampMs = timestampMs,
        isGroupChat = false,
        isGroupSummary = isGroupSummary,
        replyAction = null,
        remoteInput = null,
        availability = availability
    )

    @Test
    fun `prefers replyable notification over summary and tracks removals`() {
        var now = 10_000L
        val store = WhatsAppNotificationStore(clockMs = { now })
        store.onNotificationPosted(makeRecord("chat1", "Alice", 9_000L, ReplyAvailabilityStatus.AVAILABLE))
        store.onNotificationPosted(
            makeRecord("summary", "WhatsApp", 9_500L, ReplyAvailabilityStatus.UNAVAILABLE, isGroupSummary = true)
        )

        val active: ActiveNotificationSession? = store.activeSession.value
        assertNotNull(active)
        assertEquals("Alice", active!!.senderDisplay)
        assertTrue(active.isReplySupported)

        store.onNotificationRemoved("chat1")
        assertNull(store.activeSession.value)
    }

    @Test
    fun `marks target submitted and blocks duplicate check`() {
        val store = WhatsAppNotificationStore(clockMs = { 10_000L })
        val rec = makeRecord("chat2", "Bob", 5_000L, ReplyAvailabilityStatus.AVAILABLE)
        store.onNotificationPosted(rec)
        assertFalse(store.isAlreadySubmitted(rec.targetToken))

        store.markSubmitted(rec.targetToken)
        assertTrue(store.isAlreadySubmitted(rec.targetToken))
        assertEquals(ReplyAvailabilityStatus.ALREADY_REPLIED, store.activeSession.value?.availability)
    }

    @Test
    fun `marks expired notification as stale`() {
        var now = 10_000L
        val store = WhatsAppNotificationStore(clockMs = { now })
        val rec = makeRecord("chat3", "Carol", 10_000L, ReplyAvailabilityStatus.AVAILABLE)
        store.onNotificationPosted(rec)
        assertTrue(store.activeSession.value!!.isReplySupported)

        // Advance past 30-minute staleness threshold
        now += 31 * 60 * 1000L
        val dispatched = store.getRecordForDispatch(rec.targetToken)
        assertEquals(ReplyAvailabilityStatus.STALE, dispatched?.availability)
        assertFalse(store.activeSession.value!!.isReplySupported)
    }
}
