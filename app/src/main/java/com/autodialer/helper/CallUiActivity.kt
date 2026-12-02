package com.autodialer.helper

import android.app.Activity
import android.os.Bundle
import android.telecom.Call
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class CallUiActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        render()
    }

    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val call = CallRegistry.get()
        val number = call?.details?.handle?.schemeSpecificPart ?: "Call details unavailable"
        val incoming = call?.details?.callDirection == Call.Details.DIRECTION_INCOMING
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(28, 28, 28, 28) }
        root.addView(TextView(this).apply { text = if (incoming) "Incoming call" else "Call"; textSize = 25f; gravity = Gravity.CENTER })
        root.addView(TextView(this).apply { text = number; textSize = 20f; gravity = Gravity.CENTER; setPadding(0, 18, 0, 28) })
        if (call != null && incoming && call.state == Call.STATE_RINGING) {
            root.addView(Button(this).apply { text = "Answer"; setOnClickListener { call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY); finish() } })
            root.addView(Button(this).apply { text = "Decline"; setOnClickListener { call.reject(false, null); finish() } })
        } else if (call != null) {
            root.addView(Button(this).apply { text = "End call"; setOnClickListener { call.disconnect(); finish() } })
        } else {
            root.addView(Button(this).apply { text = "Return to Auto Call Helper"; setOnClickListener { finish() } })
        }
        setContentView(root)
    }
}
