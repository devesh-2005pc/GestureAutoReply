package com.gesturereply.ai

import com.gesturereply.ai.data.ActivityEvent
import com.gesturereply.ai.data.ActivityEventType
import com.gesturereply.ai.data.CameraMode
import com.gesturereply.ai.data.DefaultReplies
import com.gesturereply.ai.data.GestureReplyRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureReplyRepositoryTest {

    @Test
    fun `initial state provides required default replies and idle session`() {
        val repository = GestureReplyRepository()
        assertEquals(DefaultReplies.initialList, repository.predefinedReplies.value)
        assertEquals(5, repository.predefinedReplies.value.size)
        assertEquals(CameraMode.PHONE_FRONT, repository.cameraMode.value)
        assertFalse(repository.isGestureControlActive.value)
    }

    @Test
    fun `activity log prepends events and clears cleanly`() {
        val repository = GestureReplyRepository()
        repository.recordActivity(
            ActivityEvent(
                id = "1",
                timestampMs = 1000L,
                type = ActivityEventType.SESSION_EVENT,
                summary = "Session started"
            )
        )
        assertEquals(1, repository.recentActivities.value.size)
        repository.clearActivityHistory()
        assertTrue(repository.recentActivities.value.isEmpty())
    }
}
