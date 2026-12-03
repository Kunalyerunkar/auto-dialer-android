package com.autodialer.helper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import androidx.core.app.NotificationCompat

class AutoInCallService : InCallService() {
    companion object {
        @Volatile var activeService: AutoInCallService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        activeService = this
    }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    fun setCallMuted(muted: Boolean) { setMuted(muted) }
    fun setSpeakerEnabled(enabled: Boolean) {
        setAudioRoute(if (enabled) android.telecom.CallAudioState.ROUTE_SPEAKER
            else android.telecom.CallAudioState.ROUTE_EARPIECE)
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            QueueEngine.onTelecomCallStateChanged(this@AutoInCallService, call, state)
            showCallNotification(call)
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallRegistry.add(call)
        QueueEngine.onCallAdded(this, call)
        call.registerCallback(callback)
        QueueEngine.onTelecomCallStateChanged(this, call, call.state)
        showCallNotification(call)
    }

    override fun onCallRemoved(call: Call) {
        // Capture the queue match before clearing the active call/contact state.
        val wasQueueCall = QueueEngine.isQueueCallObject(this, call)
        call.unregisterCallback(callback)
        QueueEngine.onCallRemoved(this, call, wasQueueCall)
        CallRegistry.remove(call)
        super.onCallRemoved(call)
        val remainingCall = CallRegistry.get()
        if (remainingCall == null) getSystemService(NotificationManager::class.java).cancel(1001)
        else showCallNotification(remainingCall)
    }

    private fun showCallNotification(call: Call) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "active_calls"
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Phone calls", NotificationManager.IMPORTANCE_HIGH))
        }
        val intent = Intent(this, CallUiActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(this, 1001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val incoming = call.details.callDirection == Call.Details.DIRECTION_INCOMING
        // Android 14+ lets the user/OEM revoke full-screen intent access.
        // Keep the high-priority call notification usable when FSI is unavailable.
        val fullScreenAllowed = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
        val title = call.details.handle?.schemeSpecificPart ?: "Phone call"
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "Incoming call" else "Call in progress")
            .setContentText(title)
            .setCategory(Notification.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(pending)
            .setFullScreenIntent(if (incoming && fullScreenAllowed) pending else null, incoming && fullScreenAllowed)
            .build()
        manager.notify(1001, notification)
    }
}
