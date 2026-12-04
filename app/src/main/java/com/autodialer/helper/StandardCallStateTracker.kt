package com.autodialer.helper

/**
 * Conservative state tracker for Standard Mode, where Android exposes global
 * phone state rather than a dependable per-call object.
 */
internal enum class StandardCallEnd {
    NONE,
    COMPLETED,
    INTERRUPTED,
    UNCONFIRMED
}

internal class StandardCallStateTracker {
    private var sawOffhook = false
    private var incomingCallInterrupted = false

    fun onIncomingRinging() {
        incomingCallInterrupted = true
    }

    fun onOffhook() {
        if (!incomingCallInterrupted) sawOffhook = true
    }

    fun onIdle(): StandardCallEnd = when {
        incomingCallInterrupted -> {
            reset()
            StandardCallEnd.INTERRUPTED
        }
        sawOffhook -> {
            reset()
            StandardCallEnd.COMPLETED
        }
        else -> StandardCallEnd.NONE
    }

    /** Called only after a delayed recovery window, never on an immediate IDLE read. */
    fun onIdleTimeout(): StandardCallEnd = when {
        incomingCallInterrupted -> {
            reset()
            StandardCallEnd.INTERRUPTED
        }
        sawOffhook -> {
            reset()
            StandardCallEnd.COMPLETED
        }
        else -> {
            reset()
            StandardCallEnd.UNCONFIRMED
        }
    }

    fun reset() {
        sawOffhook = false
        incomingCallInterrupted = false
    }
}
