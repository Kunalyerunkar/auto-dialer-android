package com.autodialer.helper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var db: ContactDb
    private lateinit var listBox: LinearLayout
    private lateinit var statsPanel: LinearLayout
    private lateinit var sessionBadge: TextView
    private lateinit var officeModePanel: LinearLayout
    private val csvRequest = 42
    private val permissionRequest = 41
    private val officeModeRequest = 43

    private val navy = Color.rgb(16, 32, 58)
    private val ink = Color.rgb(28, 42, 62)
    private val muted = Color.rgb(112, 126, 146)
    private val blue = Color.rgb(48, 112, 238)
    private val cyan = Color.rgb(73, 204, 220)
    private val page = Color.rgb(244, 247, 251)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = ContactDb(this)
        if (intent?.action == Intent.ACTION_DIAL) {
            showDialPad(intent.data)
            return
        }
        buildScreen()
        refresh()
        requestCallPermission()
    }

    override fun onResume() {
        super.onResume()
        if (::statsPanel.isInitialized) refresh()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(page)
            isVerticalScrollBarEnabled = false
        }
        val pageContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        scroll.addView(pageContent)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(22))
            background = roundedGradient(intArrayOf(navy, Color.rgb(29, 65, 111)), 24)
        }
        header.addView(label("RINGFLOW", 12f, cyan, true).apply { letterSpacing = 0.16f })
        header.addView(label("Your calls.\nIn a smooth flow.", 27f, Color.WHITE, true).apply {
            setPadding(0, dp(10), 0, dp(6))
        })
        header.addView(label("Smart Call Queue  •  Simple, organised calling", 13f, Color.rgb(218, 229, 244), false))
        sessionBadge = label("SESSION PAUSED", 11f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(61, 82, 111), 30)
        }
        header.addView(sessionBadge, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(18) })
        pageContent.addView(header, matchWrap())

        officeModePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(Color.WHITE, 18)
            elevation = dp(1).toFloat()
        }
        pageContent.addView(officeModePanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        pageContent.addView(sectionTitle("Overview", "Your calling activity at a glance"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(24); bottomMargin = dp(12)
        })
        statsPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageContent.addView(statsPanel)

        pageContent.addView(sectionTitle("Quick actions", "Manage your calling list"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(24); bottomMargin = dp(12)
        })
        val importRow = LinearRow()
        importRow.addView(actionTile("＋  Add contact", "Save a number manually", blue) { showAddDialog() }, weighted())
        importRow.addView(actionTile("⇧  Import CSV", "Add a contact list", Color.rgb(19, 143, 128)) { openCsvPicker() }, weighted().apply { leftMargin = dp(10) })
        pageContent.addView(importRow, matchWrap())

        pageContent.addView(actionTile("▶  Start auto-dial session", "Call pending contacts one at a time", Color.rgb(28, 104, 224)) { startSession() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        val controls = LinearRow()
        controls.addView(actionTile("Ⅱ  Pause", "Stop the queue", Color.rgb(88, 103, 126)) {
            QueueEngine.pause(this); toast("Session paused."); refresh()
        }, weighted())
        controls.addView(actionTile("↻  Reset", "Move contacts to Pending", Color.rgb(190, 117, 38)) {
            QueueEngine.pause(this); db.resetPending(); refresh()
        }, weighted().apply { leftMargin = dp(10) })
        pageContent.addView(controls, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        pageContent.addView(actionTile("▤  Call history", "View recent incoming, outgoing and missed calls", Color.rgb(75, 92, 122)) {
            startActivity(Intent(this, CallHistoryActivity::class.java))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        pageContent.addView(sectionTitle("Calling list", "Tap any contact to update its call outcome"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(26); bottomMargin = dp(12)
        })
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageContent.addView(listBox)
        setContentView(scroll)
    }

    private fun refresh() {
        if (!::statsPanel.isInitialized) return
        renderOfficeModePanel()
        val contacts = db.all()
        val counts = listOf(
            "Total contacts" to contacts.size,
            "Pending" to contacts.count { it.status == "Pending" },
            "Calling" to contacts.count { it.status == "Calling" },
            "Connected" to contacts.count { it.status == "Connected" },
            "Not answered" to contacts.count { it.status == "Not Answered" },
            "Busy" to contacts.count { it.status == "Busy" },
            "Needs review" to contacts.count { it.status == "Needs Review" }
        )
        statsPanel.removeAllViews()
        counts.chunked(2).forEach { pair ->
            val row = LinearRow()
            pair.forEachIndexed { index, entry ->
                val tint = when (entry.first) {
                    "Connected" -> Color.rgb(27, 143, 99)
                    "Calling" -> blue
                    "Needs review" -> Color.rgb(190, 117, 38)
                    else -> ink
                }
                row.addView(statCard(entry.first, entry.second.toString(), tint), weighted().apply {
                    if (index > 0) leftMargin = dp(10)
                })
            }
            if (pair.size == 1) row.addView(View(this), weighted().apply { leftMargin = dp(10) })
            statsPanel.addView(row, matchWrap().apply { bottomMargin = dp(10) })
        }

        val running = QueueEngine.isRunning(this)
        sessionBadge.text = if (running) "●  SESSION RUNNING" else "Ⅱ  SESSION PAUSED"
        sessionBadge.background = rounded(if (running) Color.rgb(22, 128, 99) else Color.rgb(61, 82, 111), 30)

        listBox.removeAllViews()
        if (contacts.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(28), dp(20), dp(28))
                background = rounded(Color.WHITE, 18)
            }
            empty.addView(label("Your list is empty", 17f, ink, true))
            empty.addView(label("Add a contact or import a CSV file to get started.", 13f, muted, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            })
            listBox.addView(empty, matchWrap())
        } else {
            contacts.forEach { contact ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = rounded(Color.WHITE, 18)
                    elevation = dp(1).toFloat()
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { showOutcomeDialog(contact) }
                }
                val initials = contact.name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    .take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
                    .ifBlank { "•" }
                val avatar = label(initials, 16f, blue, true).apply {
                    gravity = Gravity.CENTER
                    background = rounded(Color.rgb(231, 239, 255), 40)
                }
                card.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)))
                val details = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, dp(8), 0)
                }
                details.addView(label(contact.name.ifBlank { "Unnamed contact" }, 15f, ink, true))
                details.addView(label(contact.phone, 13f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
                card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                val status = label(contact.status, 11f, statusColor(contact.status), true).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(9), dp(7), dp(9), dp(7))
                    background = rounded(statusBackground(contact.status), 30)
                }
                card.addView(status)
                listBox.addView(card, matchWrap().apply { bottomMargin = dp(9) })
            }
        }
    }

    /** Optional Android default-phone role. Standard mode remains available without it. */
    private fun renderOfficeModePanel() {
        if (!::officeModePanel.isInitialized) return
        officeModePanel.removeAllViews()
        val roleManager = getSystemService(RoleManager::class.java)
        val roleAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        val roleHeld = roleAvailable && roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        officeModePanel.addView(label("OFFICE MODE", 11f, blue, true).apply { letterSpacing = 0.12f })
        officeModePanel.addView(label(
            if (roleHeld) "Office calling is enabled" else "Use RingFlow as your office phone (optional)",
            16f, ink, true
        ).apply { setPadding(0, dp(6), 0, dp(4)) })
        officeModePanel.addView(label(
            if (!roleAvailable) "This Android device does not offer the dialer role. Standard calling-list features remain available."
            else if (roleHeld) "RingFlow is currently the default Phone app. You can switch back in Android settings at any time."
            else "Standard mode works without changing your default Phone app. Enable this only if you want RingFlow to handle calls.",
            12f, muted, false
        ).apply { setPadding(0, 0, 0, dp(12)) })
        val action = when {
            !roleAvailable -> "Office Mode unavailable"
            roleHeld -> "Switch back to personal Phone app"
            else -> "Enable Office Mode"
        }
        val tile = actionTile(action, if (roleHeld) "Choose your preferred Phone app in Android settings" else "Android will ask you to approve the change", if (roleHeld) Color.rgb(88, 103, 126) else blue) {
            if (!roleAvailable) {
                toast("The Android dialer role is unavailable on this device.")
            } else if (roleHeld) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    toast("In Default apps, choose Phone and select your personal dialer.")
                } catch (_: Exception) {
                    toast("Open Android Settings → Apps → Default apps → Phone app.")
                }
            } else {
                try {
                    startActivityForResult(roleManager!!.createRequestRoleIntent(RoleManager.ROLE_DIALER), officeModeRequest)
                } catch (_: Exception) {
                    toast("Could not open Android's default Phone app selection.")
                }
            }
        }
        if (!roleAvailable) tile.alpha = 0.55f
        officeModePanel.addView(tile, matchWrap())
        if (roleHeld) {
            officeModePanel.addView(label("To turn Office Mode off, select your personal Phone app in Android's Default apps settings. Android controls this selection; RingFlow cannot change it silently.", 11f, muted, false)
                .apply { setPadding(0, dp(9), 0, 0) })
        }
    }

    @Deprecated("Legacy role request callback retained for API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == officeModeRequest) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true) {
                toast("Office Mode enabled. RingFlow is now your default Phone app.")
            } else {
                toast("Office Mode was not enabled. RingFlow remains available in Standard Mode.")
            }
            refresh()
            return
        }
        if (requestCode == csvRequest && resultCode == RESULT_OK) data?.data?.let { importCsv(it) }
    }

    private fun showOutcomeDialog(contact: Contact) {
        val outcomes = arrayOf("Pending", "Connected", "Not Answered", "Busy", "Failed", "Needs Review")
        AlertDialog.Builder(this)
            .setTitle("Update outcome")
            .setMessage(contact.name + "  •  " + contact.phone)
            .setItems(outcomes) { _, which ->
                db.updateStatus(contact.id, outcomes[which])
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
        }
        val name = EditText(this).apply { hint = "Contact name"; isSingleLine = true }
        val phone = EditText(this).apply {
            hint = "Phone number"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            isSingleLine = true
        }
        layout.addView(name)
        layout.addView(phone)
        AlertDialog.Builder(this).setTitle("Add contact").setView(layout)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val number = phone.text.toString().trim()
                if (number.isNotBlank()) { db.add(name.text.toString().trim(), number); refresh() }
                else toast("Enter a phone number.")
            }.show()
    }

    private fun startSession() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestCallPermission(); toast("Allow phone permission, then start again."); return
        }
        if (db.nextPending() == null) { toast("No pending contacts. Add contacts or reset statuses."); return }
        QueueEngine.start(this)
        refresh()
    }

    private fun requestCallPermission() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.CALL_PHONE)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.READ_PHONE_STATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), permissionRequest)
    }

    private fun openCsvPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
        }
        startActivityForResult(intent, csvRequest)
    }

    private fun importCsv(uri: Uri) {
        try {
            val stream = contentResolver.openInputStream(uri) ?: throw IllegalStateException("No stream")
            var count = 0
            stream.bufferedReader().useLines { lines ->
                lines.drop(1).forEach { line ->
                    val parts = parseCsvRow(line)
                    if (parts.size >= 2) {
                        val name = parts[0].trim()
                        val phone = parts[1].trim()
                        if (phone.isNotBlank()) { db.add(name, phone); count++ }
                    }
                }
            }
            toast("Imported $count contacts.")
            refresh()
        } catch (_: Exception) {
            toast("Import failed. Save the spreadsheet as CSV UTF-8 with Name and Phone columns.")
        }
    }

    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { cells.add(cell.toString()); cell.setLength(0) }
                else -> cell.append(ch)
            }
            i++
        }
        cells.add(cell.toString())
        return cells
    }

    private fun showDialPad(initialUri: Uri?) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(30), dp(24), dp(24))
            setBackgroundColor(page)
        }
        root.addView(label("RingFlow", 26f, navy, true))
        root.addView(label("Enter a number to place a call", 14f, muted, false).apply { setPadding(0, dp(8), 0, dp(20)) })
        val number = EditText(this).apply {
            hint = "Phone number"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(initialUri?.schemeSpecificPart.orEmpty())
            textSize = 22f
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(Color.WHITE, 14)
        }
        root.addView(number, matchWrap().apply { bottomMargin = dp(18) })
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
        keys.chunked(3).forEach { rowKeys ->
            val row = LinearRow()
            rowKeys.forEach { digit ->
                row.addView(actionTile(digit, "", Color.WHITE) {
                    number.append(digit)
                }.apply { setTextColor(ink); textSize = 21f }, weighted().apply { rightMargin = dp(5); bottomMargin = dp(5) })
            }
            root.addView(row, matchWrap())
        }
        root.addView(actionTile("Call", "Place this call", blue) {
            val value = number.text.toString().trim()
            if (value.isBlank()) { toast("Enter a phone number."); return@actionTile }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                requestCallPermission(); toast("Allow phone permission and try again."); return@actionTile
            }
            try {
                (getSystemService(TELECOM_SERVICE) as android.telecom.TelecomManager)
                    .placeCall(Uri.fromParts("tel", value, null), Bundle())
            } catch (_: Exception) { toast("Android could not place this call.") }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        setContentView(root)
    }

    private fun sectionTitle(title: String, subtitle: String): LinearLayout {
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        block.addView(label(title, 19f, ink, true))
        block.addView(label(subtitle, 12f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
        return block
    }

    private fun statCard(title: String, value: String, valueColor: Int): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(Color.WHITE, 16)
            elevation = dp(1).toFloat()
            if (title == "Needs review") {
                isClickable = true
                isFocusable = true
                setOnClickListener { showReviewScreen() }
            }
        }
        card.addView(label(value, 23f, valueColor, true))
        card.addView(label(title, 12f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
        return card
    }

    private fun showReviewScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(24))
            setBackgroundColor(page)
        }
        root.addView(label("Needs Review", 23f, navy, true))
        val reviewContacts = db.all().filter { it.status == "Needs Review" }
        if (reviewContacts.isEmpty()) {
            root.addView(label("No contacts need review.", 14f, muted, false).apply {
                setPadding(0, dp(14), 0, 0)
            })
        } else {
            reviewContacts.forEach { contact ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(15), dp(14), dp(15), dp(14))
                    background = rounded(Color.WHITE, 16)
                }
                val update = label("Update Outcome", 14f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    background = rounded(blue, 12)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { showOutcomeDialog(contact) }
                }
                item.addView(update, matchWrap())
                item.addView(label(contact.name, 15f, ink, true).apply {
                    setPadding(0, dp(12), 0, dp(3))
                })
                item.addView(label(contact.phone, 13f, muted, false))
                root.addView(item, matchWrap().apply { topMargin = dp(10) })
            }
        }
        root.addView(label("Back", 14f, blue, true).apply {
            setPadding(0, dp(22), 0, dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { buildScreen(); refresh() }
        })
        setContentView(root)
    }

    private fun actionTile(title: String, subtitle: String, color: Int, action: () -> Unit): TextView {
        return label(title + if (subtitle.isNotEmpty()) "\n$subtitle" else "", 14f,
            if (color == Color.WHITE) ink else Color.WHITE, true).apply {
            setPadding(dp(15), dp(15), dp(15), dp(15))
            background = rounded(color, 16)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(54)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        }

    private fun LinearRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun roundedGradient(colors: IntArray, radius: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = dp(radius).toFloat() }

    private fun statusColor(status: String): Int = when (status) {
        "Connected" -> Color.rgb(20, 130, 91)
        "Calling" -> blue
        "Not Answered" -> Color.rgb(166, 107, 25)
        "Busy" -> Color.rgb(166, 91, 25)
        "Failed" -> Color.rgb(190, 54, 54)
        "Needs Review" -> Color.rgb(166, 107, 25)
        else -> Color.rgb(91, 106, 128)
    }

    private fun statusBackground(status: String): Int = when (status) {
        "Connected" -> Color.rgb(226, 246, 237)
        "Calling" -> Color.rgb(231, 239, 255)
        "Failed" -> Color.rgb(255, 234, 234)
        "Not Answered", "Busy", "Needs Review" -> Color.rgb(255, 244, 222)
        else -> Color.rgb(239, 242, 247)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
