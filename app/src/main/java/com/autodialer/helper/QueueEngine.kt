package com.autodialer.helper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Queue for ordinary phone apps. The system Phone app remains the call UI.
 * READ_PHONE_STATE lets us detect OFFHOOK -> IDLE and advance the queue.
 */
object QueueEngine {
    private const val PREFS = "dial_queue"
    private const val ACTIVE = "session_active"
    private const val CURRENT_ID = "current_contact_id"
    private var telephony: TelephonyManager? = null
    private var listener: PhoneStateListener? = null
    private var sawOffhook = false
    private var handlingCall = false

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isRunning(context: Context) = prefs(context).getBoolean(ACTIVE, false)
    fun currentId(context: Context) = prefs(context).getLong(CURRENT_ID, -1L)
    fun isQueueCall(context: Context) = currentId(context) > 0
    fun isQueueCallObject(call: android.telecom.Call) = false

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
                if (!isRunning(context)) return
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> pause(context)
                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        if (currentId(context) > 0) sawOffhook = true
                        handlingCall = true
                    }
                    TelephonyManager.CALL_STATE_IDLE -> {
                        if (handlingCall && sawOffhook && currentId(context) > 0) {
                            handlingCall = false
                            sawOffhook = false
                            val id = currentId(context)
                            ContactDb(context).updateStatus(id, "Needs Review")
                            prefs(context).edit().putLong(CURRENT_ID, -1L).apply()
                            Handler(Looper.getMainLooper()).postDelayed({
                                if (isRunning(context)) dialNext(context)
                            }, 1800L)
                        }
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
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            pause(context); return
        }
        val db = ContactDb(context)
        val contact = db.nextPending()
        if (contact == null) {
            prefs(context).edit().putBoolean(ACTIVE, false).putLong(CURRENT_ID, -1L).apply()
            return
        }
        // Android does not reliably expose answered, busy or no-answer outcomes to a non-default dialer.
        // Keep the contact in Calling until the call ends, then require outcome review.
        db.updateStatus(contact.id, "Calling")
        prefs(context).edit().putLong(CURRENT_ID, contact.id).apply()
        sawOffhook = false
        handlingCall = false
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_CALL).apply {
                data = Uri.fromParts("tel", contact.phone, null)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            db.updateStatus(contact.id, "Pending")
            prefs(context).edit().putLong(CURRENT_ID, -1L).putBoolean(ACTIVE, false).apply()
        }
    }

    fun onCallAdded(context: Context, call: android.telecom.Call) {
        if (call.details.callDirection == android.telecom.Call.Details.DIRECTION_INCOMING) pause(context)
    }

    fun onCallRemoved(context: Context, call: android.telecom.Call, wasQueueCall: Boolean) { }
}
