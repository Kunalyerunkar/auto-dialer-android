package com.autodialer.helper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat

/** Central place for RingFlow permissions, phone mode, history and app information. */
class SettingsActivity : Activity() {
    private val navy = 0xFF10203A.toInt()
    private val ink = 0xFF1C2A3E.toInt()
    private val muted = 0xFF708092.toInt()
    private val blue = 0xFF3070EE.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() { super.onResume(); if (contentViewReady) render() }
    private var contentViewReady = false

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
            setBackgroundColor(0xFFF4F7FB.toInt())
        }
        root.addView(TextView(this).apply {
            text = "Settings"; textSize = 28f; setTextColor(navy)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Manage RingFlow and Android calling permissions"
            textSize = 14f; setTextColor(muted); setPadding(0, dp(5), 0, dp(18))
        })
        section(root, "Calling mode")
        val role = getSystemService(RoleManager::class.java)
        val isDialer = role?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        tile(root, if (isDialer) "Office Mode is enabled" else "Standard Mode is active",
            if (isDialer) "RingFlow is currently the default Phone app. Tap to manage the default app." else "RingFlow works without replacing your phone app. Office Mode is optional.") {
            try { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        section(root, "Permissions")
        permissionTile(root, "Place calls", Manifest.permission.CALL_PHONE)
        permissionTile(root, "Phone state", Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 33) permissionTile(root, "Call notifications", Manifest.permission.POST_NOTIFICATIONS)
        tile(root, "Open RingFlow app settings", "Review permissions, notifications and battery settings") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        section(root, "Call records")
        tile(root, "Call history", "View device call history and call durations when Android allows access") {
            startActivity(Intent(this, CallHistoryActivity::class.java))
        }
        section(root, "About")
        tile(root, "RingFlow", "Smart Business Calling Assistant\nVersion 0.10.0 · Office Mode preview") {
            AlertDialog.Builder(this).setTitle("About RingFlow")
                .setMessage("RingFlow helps organise outbound business calls with a sequential queue, contact management and call outcomes. Standard Mode does not require RingFlow to become the default Phone app.").setPositiveButton("OK", null).show()
        }
        tile(root, "Back to dashboard", "Return to your calling queue") { finish() }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root) }
        setContentView(scroll)
        contentViewReady = true
    }

    private fun section(root: LinearLayout, title: String) {
        root.addView(TextView(this).apply {
            text = title; textSize = 17f; setTextColor(navy)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(18), 0, dp(8))
        })
    }

    private fun permissionTile(root: LinearLayout, title: String, permission: String) {
        val granted = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        tile(root, "$title · ${if (granted) "Allowed" else "Not granted"}",
            if (granted) "Android permission is available." else "Tap to open Android settings and review this permission.") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun tile(root: LinearLayout, title: String, subtitle: String, action: () -> Unit) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.WHITE); cornerRadius = dp(16).toFloat()
            }
            elevation = dp(1).toFloat()
            isClickable = true; isFocusable = true
            setOnClickListener { action() }
        }
        item.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        item.addView(TextView(this).apply {
            text = subtitle; textSize = 12f; setTextColor(muted); setPadding(0, dp(5), 0, 0)
        })
        root.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
