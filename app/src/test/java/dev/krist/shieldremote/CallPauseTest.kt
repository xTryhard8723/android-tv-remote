package dev.krist.shieldremote

import dev.krist.shieldremote.features.CallAction
import dev.krist.shieldremote.features.CallPauseLogic
import dev.krist.shieldremote.features.CallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CallPauseTest {
    @Test fun ringingPausesOnceEvenIfOffhookFollows() {
        val l = CallPauseLogic()
        assertEquals(CallAction.PAUSE, l.onCallState(CallState.RINGING, true, false, connected = true, tvAwake = true))
        assertEquals(CallAction.NONE, l.onCallState(CallState.OFFHOOK, true, false, connected = true, tvAwake = true))
        assertEquals(CallAction.NONE, l.onCallState(CallState.IDLE, true, false, connected = true, tvAwake = true))
    }

    @Test fun outgoingCallOffhookPauses() {
        val l = CallPauseLogic()
        assertEquals(CallAction.PAUSE, l.onCallState(CallState.OFFHOOK, true, false, connected = true, tvAwake = true))
    }

    @Test fun resumesOnlyIfWePausedAndResumeEnabled() {
        val l = CallPauseLogic()
        l.onCallState(CallState.RINGING, true, true, connected = true, tvAwake = true)
        assertEquals(CallAction.PLAY, l.onCallState(CallState.IDLE, true, true, connected = true, tvAwake = true))

        val noResume = CallPauseLogic()
        noResume.onCallState(CallState.RINGING, true, false, connected = true, tvAwake = true)
        assertEquals(CallAction.NONE, noResume.onCallState(CallState.IDLE, true, false, connected = true, tvAwake = true))

        val neverPaused = CallPauseLogic()
        assertEquals(CallAction.NONE, neverPaused.onCallState(CallState.IDLE, true, true, connected = true, tvAwake = true))
    }

    @Test fun disabledIsNoOp() {
        val l = CallPauseLogic()
        assertEquals(CallAction.NONE, l.onCallState(CallState.RINGING, false, true, connected = true, tvAwake = true))
        assertFalse(l.pausedByUs)
        assertEquals(CallAction.NONE, l.onCallState(CallState.IDLE, false, true, connected = true, tvAwake = true))
    }

    @Test fun doesNotPauseWhenDisconnectedOrAsleep() {
        val l = CallPauseLogic()
        assertEquals(CallAction.NONE, l.onCallState(CallState.RINGING, true, true, connected = false, tvAwake = true))
        assertEquals(CallAction.NONE, l.onCallState(CallState.RINGING, true, true, connected = true, tvAwake = false))
        assertFalse(l.pausedByUs)
    }

    @Test fun missedCallRingingThenIdleResumesIfEnabled() {
        val l = CallPauseLogic()
        assertEquals(CallAction.PAUSE, l.onCallState(CallState.RINGING, true, true, true, true))
        assertEquals(CallAction.PLAY, l.onCallState(CallState.IDLE, true, true, true, true))
    }
}
