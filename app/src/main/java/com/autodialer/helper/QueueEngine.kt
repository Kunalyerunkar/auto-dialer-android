package com.autodialer.helper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.telecom.Call
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/** Sequential queue. It advances only after the exact queue-originated Telecom call is removed. */
object QueueEngine {
    private const val PREFS = "dial_queue"
    private const val ACTIVE = "session_active"
    private const val CURRENT_ID = "current_contact_id"
    private const val QUEUE_CALL = "queue_call_in_progress"
    @Volatile private var queueCall: Call? = null

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isRunning(context: Context) = prefs(context).getBoolean(ACTIVE, false)
    fun currentId(context: Context) = prefs(context).getLong(CURRENT_ID, -1L)
    fun isQueueCall(context: Context) = prefs(context).getBoolean(QUEUE_CALL, false)
    fun isQueueCallObject(call: Call) = queueCall === call

    fun start(context: Context) {
        if (CallRegistry.hasCall()) return
        prefs(context).edit().putBoolean(ACTIVE, true).apply()
        dialNext(context)
    }

    fun pause(context: Context) {
        prefs(context).edit().putBoolean(ACTIVE, false).apply()
    }

    fun stopForIncomingCall(context: Context) {
        pause(context)
    }

    fun onCallAdded(context: Context, call: Call) {
        if (call.details.callDirection == Call.Details.DIRECTION_INCOMING) {
            stopForIncomingCall(context)
        } else if (isQueueCall(context) && queueCall == null) {
            // The first outgoing call created after the queue sets its in-progress marker belongs to it.
            queueCall = call
        }
    }

    fun dialNext(context: Context) {
        if (!isRunning(context)) return
        if (CallRegistry.hasCall()) {
            // Never place a second call while Telecom reports any active/ringing call.
            pause(context)
            return
        }
        val db = ContactDb(context)
        val contact = db.nextPending()
        if (contact == null) {
            prefs(context).edit().putBoolean(ACTIVE, false).putLong(CURRENT_ID, -1L).putBoolean(QUEUE_CALL, false).apply()
            queueCall = null
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pause(context)
            return
        }
        db.updateStatus(contact.id, "Calling")
        queueCall = null
        prefs(context).edit().putLong(CURRENT_ID, contact.id).putBoolean(QUEUE_CALL, true).apply()
        try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            telecom.placeCall(Uri.fromParts("tel", contact.phone, null), Bundle())
        } catch (_: SecurityException) {
            db.updateStatus(contact.id, "Pending")
            prefs(context).edit().putLong(CURRENT_ID, -1L).putBoolean(QUEUE_CALL, false).putBoolean(ACTIVE, false).apply()
        } catch (_: Exception) {
            db.updateStatus(contact.id, "Pending")
            prefs(context).edit().putLong(CURRENT_ID, -1L).putBoolean(QUEUE_CALL, false).putBoolean(ACTIVE, false).apply()
        }
    }

    /** Called for each Telecom call; only the queue's own call may advance the list. */
    fun onCallRemoved(context: Context, call: Call, wasQueueCall: Boolean) {
        if (!wasQueueCall || queueCall !== call) return
        queueCall = null
        val prefs = prefs(context)
        val id = prefs.getLong(CURRENT_ID, -1L)
        if (id > 0) ContactDb(context).updateStatus(id, "Attempted")
        prefs.edit().putLong(CURRENT_ID, -1L).putBoolean(QUEUE_CALL, false).apply()
        if (isRunning(context)) {
            Handler(context.mainLooper).postDelayed({
                if (CallRegistry.hasCall()) pause(context) else dialNext(context)
            }, 1800L)
        }
    }
}
