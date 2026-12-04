package com.autodialer.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class StandardCallStateTrackerTest {
    @Test fun idleBeforeCallStartsDoesNotCompleteOrAdvanceQueue() {
        val tracker = StandardCallStateTracker()
        assertEquals(StandardCallEnd.NONE, tracker.onIdle())
    }

    @Test fun offhookThenIdleConfirmsCallCycleEnded() {
        val tracker = StandardCallStateTracker()
        tracker.onOffhook()
        assertEquals(StandardCallEnd.COMPLETED, tracker.onIdle())
    }

    @Test fun incomingCallInterruptsQueuedCallAndRequiresReview() {
        val tracker = StandardCallStateTracker()
        tracker.onIncomingRinging()
        tracker.onOffhook()
        assertEquals(StandardCallEnd.INTERRUPTED, tracker.onIdle())
    }

    @Test fun idleTimeoutWithoutOffhookIsUnconfirmedNotCompleted() {
        val tracker = StandardCallStateTracker()
        assertEquals(StandardCallEnd.UNCONFIRMED, tracker.onIdleTimeout())
    }

    @Test fun idleTimeoutAfterOffhookConfirmsCompletion() {
        val tracker = StandardCallStateTracker()
        tracker.onOffhook()
        assertEquals(StandardCallEnd.COMPLETED, tracker.onIdleTimeout())
    }

    @Test fun incomingCallTimeoutRemainsInterrupted() {
        val tracker = StandardCallStateTracker()
        tracker.onIncomingRinging()
        assertEquals(StandardCallEnd.INTERRUPTED, tracker.onIdleTimeout())
    }
}
