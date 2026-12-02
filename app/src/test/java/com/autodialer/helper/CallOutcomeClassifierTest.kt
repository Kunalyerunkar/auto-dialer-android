package com.autodialer.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class CallOutcomeClassifierTest {
    @Test fun remoteDisconnectBeforeActiveMeansNotAnswered() {
        assertEquals("Not Answered", CallOutcomeClassifier.fromDisconnectCode(3, false))
    }

    @Test fun remoteDisconnectAfterActiveMeansConnected() {
        assertEquals("Connected", CallOutcomeClassifier.fromDisconnectCode(3, true))
    }

    @Test fun busyDisconnectMeansBusy() {
        assertEquals("Busy", CallOutcomeClassifier.fromDisconnectCode(7, false))
    }

    @Test fun networkErrorMeansFailed() {
        assertEquals("Failed", CallOutcomeClassifier.fromDisconnectCode(1, false))
    }

    @Test fun restrictedCallMeansFailed() {
        assertEquals("Failed", CallOutcomeClassifier.fromDisconnectCode(8, false))
    }

    @Test fun ambiguousDisconnectMeansNeedsReview() {
        assertEquals("Needs Review", CallOutcomeClassifier.fromDisconnectCode(0, false))
        assertEquals("Needs Review", CallOutcomeClassifier.fromDisconnectCode(4, false))
        assertEquals("Needs Review", CallOutcomeClassifier.fromDisconnectCode(6, false))
    }
}
