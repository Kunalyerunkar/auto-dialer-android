package com.autodialer.helper

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** State-aware in-call UI for the optional default-dialer role. */
class CallUiActivity : Activity() {
    private var observedCall: Call? = null
    private var muted = false
    private var speaker = false
    private var keypadVisible = false
    private val navy = Color.rgb(16, 32, 58)
    private val white = Color.WHITE
    private val mutedText = Color.rgb(190, 205, 224)
    private val blue = Color.rgb(48, 112, 238)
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
            Call.STATE_CONNECTING -> "Connecting…"
            Call.STATE_DIALING -> "Dialling…"
            Call.STATE_RINGING -> "Ringing…"
            Call.STATE_ACTIVE -> "Connected"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_DISCONNECTING -> "Ending call…"
            Call.STATE_DISCONNECTED -> "Call ended"
            else -> "Waiting for Android call status"
        }
        val rawNumber = call?.details?.handle?.schemeSpecificPart.orEmpty()
        val contact = ContactDb(this).all().firstOrNull {
            it.phone.filter(Char::isDigit).takeLast(10) == rawNumber.filter(Char::isDigit).takeLast(10)
        }
        val displayName = contact?.name?.takeIf { it.isNotBlank() } ?: rawNumber.ifBlank { "Call details unavailable" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(30), dp(24), dp(28))
            setBackgroundColor(navy)
        }
        root.addView(text("RINGFLOW", 13f, Color.rgb(73, 204, 220), true).apply {
            letterSpacing = .18f
        })
        root.addView(text(if (incoming && call?.state == Call.STATE_RINGING) "Incoming call" else "Call in progress", 15f, mutedText, false).apply {
            setPadding(0, dp(28), 0, dp(20))
        })
        val avatar = text(displayName.firstOrNull()?.uppercase() ?: "R", 30f, white, true).apply {
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(48, 76, 116))
            }
        }
        root.addView(avatar, LinearLayout.LayoutParams(dp(88), dp(88)))
        root.addView(text(displayName, 24f, white, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(5))
        })
        if (contact != null && rawNumber.isNotBlank()) {
            root.addView(text(rawNumber, 15f, mutedText, false))
        }
        root.addView(text(stateText, 16f, if (call?.state == Call.STATE_ACTIVE) Color.rgb(75, 214, 157) else mutedText, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(30))
        })

        if (call != null && incoming && call.state == Call.STATE_RINGING) {
            val answer = button("Answer", Color.rgb(22, 145, 101)) {
                call.answer(VideoProfile.STATE_AUDIO_ONLY); render()
            }
            val decline = button("Decline", Color.rgb(205, 58, 65)) { call.reject(false, null); finish() }
            root.addView(answer, fullButton())
            root.addView(decline, fullButton())
        } else if (call != null && call.state != Call.STATE_DISCONNECTED) {
            val row1 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            row1.addView(control(if (muted) "Unmute" else "Mute", muted) {
                muted = !muted
                AutoInCallService.activeService?.setCallMuted(muted)
                render()
            }, controlParams())
            row1.addView(control(if (keypadVisible) "Hide keypad" else "Keypad", keypadVisible) {
                keypadVisible = !keypadVisible; render()
            }, controlParams())
            row1.addView(control(if (speaker) "Speaker off" else "Speaker", speaker) {
                speaker = !speaker
                AutoInCallService.activeService?.setSpeakerEnabled(speaker)
                render()
            }, controlParams())
            root.addView(row1, fullButton())

            val row2 = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
            if (call.details.can(Call.Details.CAPABILITY_HOLD)) {
                row2.addView(control(if (call.state == Call.STATE_HOLDING) "Resume" else "Hold", call.state == Call.STATE_HOLDING) {
                    if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
                    render()
                }, controlParams())
            }
            row2.addView(control("End call", false, Color.rgb(205, 58, 65)) { call.disconnect(); finish() }, controlParams())
            root.addView(row2, fullButton())

            if (keypadVisible) root.addView(buildKeypad(call), fullButton())
            root.addView(text("Call controls depend on Android and your mobile operator.", 11f, mutedText, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, 0)
            })
        } else {
            root.addView(text("Android has not provided an active call to RingFlow. Your phone app may still be handling the call.", 14f, mutedText, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(20))
            })
            root.addView(button("Return to RingFlow", blue) { finish() }, fullButton())
        }
        setContentView(root)
    }

    private fun buildKeypad(call: Call): View {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").chunked(3).forEach { digits ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            digits.forEach { digit ->
                row.addView(control(digit, false) {
                    call.playDtmfTone(digit[0])
                    call.stopDtmfTone()
                }, controlParams())
            }
            panel.addView(row)
        }
        return panel
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun button(value: String, color: Int, action: () -> Unit) = Button(this).apply {
        text = value; setTextColor(white)
        backgroundTintList = android.content.res.ColorStateList.valueOf(color)
        setOnClickListener { action() }
    }

    private fun control(value: String, selected: Boolean, color: Int = Color.rgb(48, 76, 116), action: () -> Unit) =
        button(value, if (selected) blue else color, action)

    private fun fullButton() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
    private fun controlParams() = LinearLayout.LayoutParams(0, dp(64), 1f).apply {
        setMargins(dp(4), dp(4), dp(4), dp(4))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
