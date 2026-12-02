package com.autodialer.helper

import android.app.Activity
import android.os.Bundle
import android.telecom.Call
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** State-aware in-call UI for the optional default-dialer role. */
class CallUiActivity : Activity() {
    private var observedCall: Call? = null
    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) { runOnUiThread { render() } }
        override fun onDetailsChanged(call: Call, details: Call.Details) { runOnUiThread { render() } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        render()
    }
    override fun onResume() { super.onResume(); render() }
    override fun onDestroy() {
        observedCall?.unregisterCallback(callback)
        observedCall = null
        super.onDestroy()
    }

    private fun render() {
        val call = CallRegistry.get()
        if (observedCall !== call) {
            observedCall?.unregisterCallback(callback)
            observedCall = call
            observedCall?.registerCallback(callback)
        }
        val incoming = call?.details?.callDirection == Call.Details.DIRECTION_INCOMING
        val stateText = when (call?.state) {
            Call.STATE_NEW -> "Preparing call"
            Call.STATE_CONNECTING -> "Connecting"
            Call.STATE_DIALING -> "Dialling"
            Call.STATE_RINGING -> "Ringing"
            Call.STATE_ACTIVE -> "Connected"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_DISCONNECTING -> "Ending call"
            Call.STATE_DISCONNECTED -> "Call ended"
            else -> "Call status unavailable"
        }
        val number = call?.details?.handle?.schemeSpecificPart ?: "Call details unavailable"
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(28, 28, 28, 28) }
        root.addView(TextView(this).apply {
            text = if (incoming && call?.state == Call.STATE_RINGING) "Incoming call" else "RingFlow call"
            textSize = 25f; gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = number; textSize = 20f; gravity = Gravity.CENTER; setPadding(0, 18, 0, 8)
        })
        root.addView(TextView(this).apply {
            text = stateText; textSize = 15f; gravity = Gravity.CENTER; setPadding(0, 0, 0, 24)
        })

        if (call != null && incoming && call.state == Call.STATE_RINGING) {
            root.addView(Button(this).apply { text = "Answer"; setOnClickListener { call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY); render() } })
            root.addView(Button(this).apply { text = "Decline"; setOnClickListener { call.reject(false, null); finish() } })
        } else if (call != null && call.state != Call.STATE_DISCONNECTED) {
            // Call.can() is the Telecom API for checking whether a call supports a capability.
            if (call.details.can(Call.Details.CAPABILITY_HOLD)) {
                root.addView(Button(this).apply {
                    text = if (call.state == Call.STATE_HOLDING) "Resume call" else "Hold call"
                    setOnClickListener { if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold() }
                })
            }
            root.addView(Button(this).apply { text = "End call"; setOnClickListener { call.disconnect(); finish() } })
        } else {
            root.addView(Button(this).apply { text = "Return to RingFlow"; setOnClickListener { finish() } })
        }
        setContentView(root)
    }
}
