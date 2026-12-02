package com.autodialer.helper

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Minimal ACTION_DIAL keypad required when the user opts into the default Phone role. */
class DialerActivity : Activity() {
    private lateinit var number: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildDialPad(intent?.data)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::number.isInitialized) number.setText(intent.data?.schemeSpecificPart.orEmpty())
    }

    private fun buildDialPad(uri: Uri?) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "RingFlow Phone"
            textSize = 25f
            gravity = Gravity.CENTER
        })
        number = EditText(this).apply {
            hint = "Enter phone number"
            textSize = 23f
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(uri?.schemeSpecificPart.orEmpty())
            gravity = Gravity.CENTER
        }
        root.addView(number, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 })

        val keys = GridLayout(this).apply {
            columnCount = 3
            rowCount = 4
            useDefaultMargins = true
        }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").forEach { digit ->
            keys.addView(Button(this).apply {
                text = digit
                textSize = 22f
                setOnClickListener { number.append(digit) }
            }, GridLayout.LayoutParams().apply {
                width = 0
                height = 58
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        root.addView(keys, LinearLayout.LayoutParams(-1, 260).apply { topMargin = 16 })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Delete"
            setOnClickListener {
                val value = number.text
                if (value.isNotEmpty()) value.delete(value.length - 1, value.length)
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply {
            text = "Call"
            setOnClickListener { placeCall() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16 })
        root.addView(Button(this).apply {
            text = "Back to RingFlow"
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun placeCall() {
        val digits = number.text.toString().trim()
        if (digits.isBlank()) {
            Toast.makeText(this, "Enter a phone number.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val telecom = getSystemService(TELECOM_SERVICE) as TelecomManager
            telecom.placeCall(Uri.fromParts("tel", digits, null), Bundle())
        } catch (_: SecurityException) {
            Toast.makeText(this, "Android did not allow RingFlow to place this call. Check the Phone role and permissions.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start the call.", Toast.LENGTH_SHORT).show()
        }
    }
}
