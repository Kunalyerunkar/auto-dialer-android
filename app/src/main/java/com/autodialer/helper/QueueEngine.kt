package com.autodialer.helper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.DisconnectCause
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.util.WeakHashMap

/**
 * Sequential calling queue.
 *
 * Standard Mode uses public telephony state only and deliberately records ambiguous
 * completions as Needs Review. Office Mode can use Telecom's per-call disconnect
 * cause and active-state history for a more precise result.
 */
object QueueEngine {
    private const val PREFS = "dial_queue"
    private const val ACTIVE = "session_active"
    private const val CURRENT_ID = "current_contact_id"
    private const val CURRENT_WAS_ACTIVE = "current_call_was_active"

    private var telephony: TelephonyManager? = null
    private var listener: PhoneStateListener? = null
    private val standardCallTracker = StandardCallStateTracker()
    private var recoveryScheduledForId = -1L

    // Bind each Telecom Call object to the contact that was current when Android
    // delivered onCallAdded. A delayed callback must never use a newer CURRENT_ID.
    private val telecomCallContactIds = WeakHashMap<Call, Long>()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isRunning(context: Context) = prefs(context).getBoolean(ACTIVE, false)
    fun currentId(context: Context) = prefs(context).getLong(CURRENT_ID, -1L)
    fun isQueueCall(context: Context) = currentId(context) > 0L

    private fun normalizeNumber(value: String?): String =
        value.orEmpty().filter { it.isDigit() }

    private fun numbersMatch(first: String?, second: String?): Boolean {
        val a = normalizeNumber(first)
        val b = normalizeNumber(second)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        // Mobile networks may expose a country-code-prefixed handle on one side only.
        return a.length >= 10 && b.length >= 10 && a.takeLast(10) == b.takeLast(10)
    }

    /** True only for a Call object explicitly associated with a queued contact. */
    fun isQueueCallObject(context: Context, call: Call): Boolean =
        synchronized(telecomCallContactIds) { telecomCallContactIds.containsKey(call) }

    fun start(context: Context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        prefs(context).edit().putBoolean(ACTIVE, true).apply()
        registerPhoneState(context.applicationContext)
        dialNext(context.applicationContext)
    }

    fun pause(context: Context) {
        prefs(context).edit().putBoolean(ACTIVE, false).apply()
    }

    fun stopForIncomingCall(context: Context) { pause(context) }

    private fun registerPhoneState(context: Context) {
        if (telephony != null) return
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val l = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                if (!isRunning(context) && currentId(context) <= 0L) return
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        if (currentId(context) > 0L) standardCallTracker.onIncomingRinging()
                        pause(context)
                    }
                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        if (currentId(context) > 0L) standardCallTracker.onOffhook()
                    }
                    TelephonyManager.CALL_STATE_IDLE -> {
                        val end = standardCallTracker.onIdle()
                        handleStandardCallEnd(context, end)
                    }
                }
            }
        }
        telephony = tm
        listener = l
        @Suppress("DEPRECATION")
        tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
    }

    fun dialNext(context: Context) {
        if (!isRunning(context)) return
        // A contact remains locked until its own call has a confirmed end or is
        // explicitly moved to Needs Review. Never start a second call over it.
        if (currentId(context) > 0L) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            pause(context)
            return
        }
        val phoneState = try {
            (context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState
        } catch (_: SecurityException) {
            pause(context)
            return
        }
        // Do not start a queued call over an unrelated/manual call already in progress.
        if (phoneState != TelephonyManager.CALL_STATE_IDLE) {
            pause(context)
            return
        }

        val db = ContactDb(context)
        val contact = db.nextPending()
        if (contact == null) {
            prefs(context).edit().putBoolean(ACTIVE, false).apply()
            clearCurrent(context)
            return
        }
        db.updateStatus(contact.id, "Calling")
        prefs(context).edit()
            .putLong(CURRENT_ID, contact.id)
            .putBoolean(CURRENT_WAS_ACTIVE, false)
            .apply()
        standardCallTracker.reset()
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_CALL).apply {
                data = Uri.fromParts("tel", contact.phone, null)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val simRoutingError = SimSelectionManager.applyToCallIntent(context, intent)
            if (simRoutingError != null) {
                db.updateStatus(contact.id, "Pending")
                clearCurrent(context)
                pause(context)
                android.widget.Toast.makeText(context, simRoutingError, android.widget.Toast.LENGTH_LONG).show()
                return
            }
            context.startActivity(intent)
            // If Android never reports the call starting, timeout to Needs Review
            // and pause; do not mistake an early IDLE state for a completed call.
            scheduleIdleRecovery(context, contact.id, 20_000L)
        } catch (_: Exception) {
            db.updateStatus(contact.id, "Pending")
            clearCurrent(context)
            pause(context)
        }
    }

    /** Called by InCallService as Telecom reports the queued outgoing call changing state. */
    fun onTelecomCallStateChanged(context: Context, call: Call, state: Int) {
        val associatedId = synchronized(telecomCallContactIds) { telecomCallContactIds[call] } ?: return
        if (associatedId != currentId(context)) return
        if (state == Call.STATE_ACTIVE) {
            prefs(context).edit().putBoolean(CURRENT_WAS_ACTIVE, true).apply()
            ContactDb(context).updateStatus(associatedId, "Connected")
        }
    }

    /** Called once from InCallService.onCallRemoved for the exact Call/contact association. */
    fun onTelecomCallRemoved(context: Context, call: Call) {
        val associatedId = synchronized(telecomCallContactIds) { telecomCallContactIds.remove(call) } ?: return
        // A stale callback for an earlier call must never update the next contact.
        if (associatedId != currentId(context)) return

        val wasActive = prefs(context).getBoolean(CURRENT_WAS_ACTIVE, false)
        val cause = call.details.disconnectCause
        val outcome = CallOutcomeClassifier.fromDisconnectCode(cause?.code ?: DisconnectCause.UNKNOWN, wasActive)
        ContactDb(context).updateStatus(associatedId, outcome)
        clearCurrent(context)
        advanceOrStop(context)
    }

    @Suppress("DEPRECATION")
    fun recoverIfIdle(context: Context) {
        val id = currentId(context)
        if (id <= 0L) return
        val state = try {
            (context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState
        } catch (_: SecurityException) {
            return
        }
        if (state == TelephonyManager.CALL_STATE_IDLE) {
            handleStandardCallEnd(context, standardCallTracker.onIdle())
            // If no start/end transition was observed, wait a full recovery window.
            // An immediate IDLE read can happen before ACTION_CALL reaches Telecom.
            if (currentId(context) == id) scheduleIdleRecovery(context, id, 20_000L)
        } else {
            scheduleIdleRecovery(context, id, 20_000L)
        }
    }

    private fun handleStandardCallEnd(context: Context, end: StandardCallEnd) {
        when (end) {
            StandardCallEnd.COMPLETED -> finishStandardCall(context)
            StandardCallEnd.INTERRUPTED -> finishInterruptedStandardCall(context)
            StandardCallEnd.NONE,
            StandardCallEnd.UNCONFIRMED -> Unit
        }
    }

    private fun finishStandardCall(context: Context) {
        val id = currentId(context)
        if (id <= 0L) return
        val db = ContactDb(context)
        val contact = db.all().firstOrNull { it.id == id }
        // Standard Mode cannot reliably distinguish connected/rejected/no-answer.
        if (contact?.status == "Calling") db.updateStatus(id, "Needs Review")
        clearCurrent(context)
        advanceOrStop(context)
    }

    private fun finishInterruptedStandardCall(context: Context) {
        val id = currentId(context)
        if (id <= 0L) return
        val db = ContactDb(context)
        val contact = db.all().firstOrNull { it.id == id }
        if (contact?.status == "Calling") db.updateStatus(id, "Needs Review")
        clearCurrent(context)
        // An incoming call interrupted the queue. Keep it paused for manual review.
        pause(context)
    }

    private fun finishUnconfirmedStandardCall(context: Context) {
        val id = currentId(context)
        if (id <= 0L) return
        val db = ContactDb(context)
        val contact = db.all().firstOrNull { it.id == id }
        if (contact?.status == "Calling") db.updateStatus(id, "Needs Review")
        clearCurrent(context)
        // No OFFHOOK was observed. Advancing could skip a contact that was never called.
        pause(context)
    }

    private fun advanceOrStop(context: Context) {
        if (!isRunning(context)) return
        if (ContactDb(context).nextPending() == null) {
            prefs(context).edit().putBoolean(ACTIVE, false).apply()
        } else {
            scheduleNext(context)
        }
    }

    @Suppress("DEPRECATION")
    private fun scheduleIdleRecovery(context: Context, contactId: Long, delay: Long) {
        if (recoveryScheduledForId == contactId) return
        recoveryScheduledForId = contactId
        Handler(Looper.getMainLooper()).postDelayed({
            if (recoveryScheduledForId == contactId) recoveryScheduledForId = -1L
            if (currentId(context) != contactId) return@postDelayed

            val state = try {
                (context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState
            } catch (_: SecurityException) {
                return@postDelayed
            }
            if (state == TelephonyManager.CALL_STATE_IDLE) {
                when (standardCallTracker.onIdleTimeout()) {
                    StandardCallEnd.COMPLETED -> finishStandardCall(context)
                    StandardCallEnd.INTERRUPTED -> finishInterruptedStandardCall(context)
                    StandardCallEnd.UNCONFIRMED -> finishUnconfirmedStandardCall(context)
                    StandardCallEnd.NONE -> finishUnconfirmedStandardCall(context)
                }
            } else {
                scheduleIdleRecovery(context, contactId, 10_000L)
            }
        }, delay)
    }

    private fun clearCurrent(context: Context) {
        prefs(context).edit()
            .putLong(CURRENT_ID, -1L)
            .putBoolean(CURRENT_WAS_ACTIVE, false)
            .apply()
        standardCallTracker.reset()
        recoveryScheduledForId = -1L
    }

    private fun scheduleNext(context: Context) {
        Handler(Looper.getMainLooper()).postDelayed({
            if (isRunning(context) && currentId(context) <= 0L) dialNext(context)
        }, 1800L)
    }

    fun onCallAdded(context: Context, call: Call) {
        if (call.details.callDirection == Call.Details.DIRECTION_INCOMING) {
            pause(context)
            return
        }
        val id = currentId(context)
        if (id <= 0L) return
        val contact = ContactDb(context).all().firstOrNull { it.id == id } ?: return
        if (numbersMatch(contact.phone, call.details.handle?.schemeSpecificPart)) {
            synchronized(telecomCallContactIds) { telecomCallContactIds[call] = id }
        }
    }

    // Kept as a compatibility shim for existing service callers.
    fun onCallRemoved(context: Context, call: Call, wasQueueCall: Boolean) {
        if (wasQueueCall) onTelecomCallRemoved(context, call)
    }
}
