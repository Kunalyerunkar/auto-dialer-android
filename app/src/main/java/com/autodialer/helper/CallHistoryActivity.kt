package com.autodialer.helper

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CallLog
import android.view.Gravity
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date

/** Read-only device call history; access is requested only after opting into Office Mode. */
class CallHistoryActivity : Activity() {
    companion object { private const val REQUEST_CALL_LOG = 71 }
    private lateinit var root: LinearLayout
    private var permissionRequestAttempted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 28, 24, 24) }
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
        render()
    }

    private fun render() {
        root.removeAllViews()
        root.addView(TextView(this).apply { text = "Call history"; textSize = 25f; setTextColor(0xFF10203A.toInt()) })
        val roles = getSystemService(RoleManager::class.java)
        if (roles?.isRoleHeld(RoleManager.ROLE_DIALER) != true) {
            message("Device call history is available here only when RingFlow is selected as the default Phone app. Standard Mode does not require that change.")
            backAction()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            message("Android has not granted RingFlow access to the device call log. This access is optional and is requested only inside Office Mode.")
            if (!permissionRequestAttempted) {
                permissionRequestAttempted = true
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CALL_LOG), REQUEST_CALL_LOG)
            } else {
                message("Permission was not granted. You can continue using RingFlow Standard Mode without call-history access.")
            }
            backAction()
            return
        }

        val cursor = try {
            contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID, CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                null, null, CallLog.Calls.DATE + " DESC"
            )
        } catch (_: SecurityException) { null }

        if (cursor == null) {
            message("Android did not allow access to the device call history on this phone.")
        } else cursor.use {
            if (it.count == 0) message("No recent calls found.")
            while (it.moveToNext()) {
                val number = it.getString(2).orEmpty()
                val name = it.getString(1).orEmpty().ifBlank { number.ifBlank { "Unknown number" } }
                val type = when (it.getInt(3)) {
                    CallLog.Calls.INCOMING_TYPE -> "Incoming"
                    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                    CallLog.Calls.MISSED_TYPE -> "Missed"
                    CallLog.Calls.REJECTED_TYPE -> "Rejected"
                    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                    CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
                    else -> "Other"
                }
                val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it.getLong(4)))
                val seconds = it.getLong(5)
                val duration = "%d:%02d".format(seconds / 60, seconds % 60)
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(14, 13, 14, 13); setBackgroundColor(0xFFF1F4F8.toInt())
                }
                item.addView(TextView(this).apply { text = name; textSize = 16f; setTextColor(0xFF1C2A3E.toInt()) })
                item.addView(TextView(this).apply {
                    text = "$number  •  $type  •  $date  •  $duration"
                    textSize = 12f; setTextColor(0xFF708092.toInt())
                })
                root.addView(item, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 9 })
            }
        }
        backAction()
    }

    private fun message(value: String) {
        root.addView(TextView(this).apply {
            text = value; textSize = 14f; setTextColor(0xFF708092.toInt()); setPadding(0, 18, 0, 12)
        })
    }
    private fun backAction() {
        root.addView(TextView(this).apply {
            text = "Back to RingFlow"; textSize = 15f; setTextColor(0xFF3070EE.toInt())
            gravity = Gravity.CENTER; setPadding(12, 24, 12, 12); setOnClickListener { finish() }
        })
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL_LOG) render()
    }
}
