package com.autodialer.helper

import android.telecom.DisconnectCause

/**
 * Conservative mapping of public Telecom disconnect signals to RingFlow outcomes.
 * ACTIVE history takes precedence over REMOTE because REMOTE also means the
 * other party ended an already-connected call.
 */
object CallOutcomeClassifier {
    fun fromDisconnectCode(code: Int, wasActive: Boolean): String {
        if (code == DisconnectCause.BUSY) return "Busy"
        if (wasActive) return "Connected"

        return when (code) {
            DisconnectCause.REMOTE -> "Not Answered"
            DisconnectCause.ERROR,
            DisconnectCause.RESTRICTED,
            DisconnectCause.CONNECTION_MANAGER_NOT_SUPPORTED -> "Failed"
            else -> "Needs Review"
        }
    }
}
