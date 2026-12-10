package com.gesturereply.ai

import com.gesturereply.ai.data.GestureCommand
import com.gesturereply.ai.replies.ReplySelectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReplySelectionManagerTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `navigation wraps cleanly across predefined replies`() {
        val manager = ReplySelectionManager(scope)
        assertEquals("Okay.", manager.selectionState.value.currentReply)

        manager.selectPrevious()
        assertEquals("I'll call you later.", manager.selectionState.value.currentReply)

        manager.selectNext()
        assertEquals("Okay.", manager.selectionState.value.currentReply)
    }

    @Test
    fun `zero-delay confirmation dispatches once and blocks duplicate target`() {
        val manager = ReplySelectionManager(scope)
        val dispatched = mutableListOf<String>()

        manager.handleCommand(
            command = GestureCommand.CONFIRM,
            activeTargetToken = "key1#100",
            cancellationWindowMs = 0L,
            onConfirmDispatch = { dispatched.add(it) }
        )
        assertEquals(listOf("Okay."), dispatched)

        // Second confirmation for same notification token must be blocked
        manager.handleCommand(
            command = GestureCommand.CONFIRM,
            activeTargetToken = "key1#100",
            cancellationWindowMs = 0L,
            onConfirmDispatch = { dispatched.add(it) }
        )
        assertEquals(1, dispatched.size)
        assertFalse(manager.selectionState.value.isAwaitingConfirmWindow)
    }
}
