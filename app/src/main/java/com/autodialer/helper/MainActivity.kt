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
import android.provider.Settings
import android.os.Bundle
import android.os.Build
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
    private var officeModeTile: TextView? = null
    private val csvRequest = 42
    private val permissionRequest = 41
    private val dialerRoleRequest = 43

    private val navy = Color.rgb(16, 32, 58)
    private val ink = Color.rgb(28, 42, 62)
    private val muted = Color.rgb(112, 126, 146)
    private val blue = Color.rgb(48, 112, 238)
    private val cyan = Color.rgb(73, 204, 220)
    private val page = Color.rgb(244, 247, 251)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = ContactDb(this)
        buildScreen()
        refresh()
        requestCallPermission()
    }

    override fun onResume() {
        super.onResume()
        if (::statsPanel.isInitialized) {
            QueueEngine.recoverIfIdle(this)
            refresh()
        }
        updateOfficeModeTile()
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
        val brandRow = LinearRow()
        brandRow.addView(label("RINGFLOW", 12f, cyan, true).apply { letterSpacing = 0.16f },
            LinearLayout.LayoutParams(0, -2, 1f))
        brandRow.addView(label("⚙  Settings", 12f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(Color.rgb(61, 82, 111), 24)
            isClickable = true
            isFocusable = true
            contentDescription = "Open RingFlow settings"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        })
        header.addView(brandRow, matchWrap())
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
        importRow.addView(actionTile("▤  Paste contacts", "Copy from Excel or WhatsApp", Color.rgb(19, 143, 128)) { showPasteDialog() }, weighted().apply { leftMargin = dp(10) })
        pageContent.addView(importRow, matchWrap())
        pageContent.addView(actionTile("⇧  Import CSV", "Import a saved contact file", Color.rgb(67, 111, 147)) { openCsvPicker() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        officeModeTile = actionTile("☎  Optional Office Mode", "Use RingFlow as the default Phone app only when you choose", Color.rgb(83, 94, 119)) {
            toggleDialerRole()
        }
        pageContent.addView(officeModeTile, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        updateOfficeModeTile()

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

        pageContent.addView(sectionTitle("Calling list", "Tap any contact to update its call outcome"), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(26); bottomMargin = dp(12)
        })
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageContent.addView(listBox)
        setContentView(scroll)
    }

    private fun refresh() {
        if (!::statsPanel.isInitialized) return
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
            empty.addView(label("Add a contact, paste a list from Excel or WhatsApp, or import a CSV file.", 13f, muted, false).apply {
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
                val remove = label("×", 22f, Color.rgb(190, 54, 54), true).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(10), 0, dp(2), 0)
                    contentDescription = "Remove contact"
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { removeContact(contact) }
                }
                card.addView(remove, LinearLayout.LayoutParams(dp(34), dp(44)))
                listBox.addView(card, matchWrap().apply { bottomMargin = dp(9) })
            }
        }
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
        val name = EditText(this).apply { hint = "Contact name (optional)"; isSingleLine = true }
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

    private fun showPasteDialog() {
        val input = EditText(this).apply {
            hint = "Paste copied rows here…\n\nExcel: Name [tab] Phone\nWhatsApp: Name on one line, number below"
            minLines = 7
            maxLines = 12
            gravity = Gravity.TOP or Gravity.START
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), 0)
            addView(label("Copy multiple rows or a WhatsApp contact list, then paste it below.", 13f, muted, false))
            addView(input, LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(12) })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Paste contacts")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Preview", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val parsed = PastedContactParser.parse(input.text.toString())
                if (parsed.isEmpty()) {
                    toast("No phone numbers found. Paste names and numbers, then try again.")
                } else {
                    dialog.dismiss()
                    showPastePreview(parsed.toMutableList())
                }
            }
        }
        dialog.show()
    }

    private fun showPastePreview(entries: MutableList<PastedContactParser.Entry>) {
        lateinit var previewDialog: AlertDialog
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        content.addView(label("Review the contacts. Tap × to remove any number before importing.", 13f, muted, false))
        val scroll = ScrollView(this)
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        entries.forEachIndexed { index, entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(6), dp(10))
                background = rounded(Color.WHITE, 12)
            }
            val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            detail.addView(label(entry.name, 14f, ink, true))
            detail.addView(label(entry.phone, 13f, muted, false).apply { setPadding(0, dp(3), 0, 0) })
            row.addView(detail, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label("×", 22f, Color.rgb(190, 54, 54), true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), 0, dp(8), 0)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    entries.removeAt(index)
                    previewDialog.dismiss()
                    showPastePreview(entries)
                }
            }, LinearLayout.LayoutParams(dp(42), dp(46)))
            rows.addView(row, matchWrap().apply { bottomMargin = dp(7) })
        }
        scroll.addView(rows)
        content.addView(scroll, LinearLayout.LayoutParams(-1, dp(300)))
        previewDialog = AlertDialog.Builder(this)
            .setTitle("Preview · ${entries.size} contacts")
            .setView(content)
            .setNegativeButton("Back", null)
            .setPositiveButton("Add contacts", null)
            .create()
        previewDialog.setOnShowListener {
            previewDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (entries.isEmpty()) {
                    toast("List is empty. Nothing to import.")
                    return@setOnClickListener
                }
                val existing = db.all().map { it.phone.filter(Char::isDigit) }.toMutableSet()
                var added = 0
                entries.forEach { entry ->
                    val digits = entry.phone.filter(Char::isDigit)
                    if (digits !in existing) {
                        db.add(entry.name, entry.phone)
                        existing.add(digits)
                        added++
                    }
                }
                previewDialog.dismiss()
                toast("Added $added contacts. Existing duplicate numbers were skipped.")
                refresh()
            }
        }
        previewDialog.show()
    }

    private fun removeContact(contact: Contact) {
        if (QueueEngine.currentId(this) == contact.id) {
            toast("This contact is currently being called. Remove it after the call finishes.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Remove contact?")
            .setMessage("Remove ${contact.name} · ${contact.phone} from the calling list?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove") { _, _ ->
                db.delete(contact.id)
                refresh()
                toast("Contact removed from the calling list.")
            }
            .show()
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
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), permissionRequest)
    }

    private fun toggleDialerRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager == null || !roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            toast("This Android device does not offer the default Phone app role.")
            return
        }
        if (roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
            AlertDialog.Builder(this)
                .setTitle("Change default Phone app")
                .setMessage("Android controls which app is the default Phone app. Open Default apps settings and select your original Phone app to switch back. RingFlow's contact list remains saved.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open settings") { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    } catch (_: Exception) {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
                .show()
        } else {
            startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER), dialerRoleRequest)
        }
    }

    private fun updateOfficeModeTile() {
        val tile = officeModeTile ?: return
        val roleManager = getSystemService(RoleManager::class.java)
        val enabled = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        tile.text = if (enabled) {
            "☎  Office Mode is ON\nRingFlow is the default Phone app · Tap to switch back"
        } else {
            "☎  Optional Office Mode\nTap to request default Phone app status · Standard Mode works without it"
        }
    }

    @Deprecated("Deprecated by Android; retained for compatibility with the project's minSdk")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == csvRequest && resultCode == RESULT_OK) {
            data?.data?.let { importCsv(it) }
        } else if (requestCode == dialerRoleRequest) {
            updateOfficeModeTile()
            if (resultCode == RESULT_OK) {
                toast("RingFlow is now the default Phone app. Allow call notifications for the incoming-call screen.")
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 44)
                }
            } else {
                toast("Default Phone app was not changed.")
            }
        }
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
                val iterator = lines.iterator()
                if (iterator.hasNext()) {
                    val first = iterator.next()
                    val header = first.lowercase()
                    val hasHeader = header.contains("name") || header.contains("phone") ||
                        header.contains("mobile") || header.contains("number")
                    val dataLines = sequence {
                        if (!hasHeader) yield(first)
                        while (iterator.hasNext()) yield(iterator.next())
                    }
                    dataLines.forEach { line ->
                    val parts = parseCsvRow(line)
                    if (parts.isNotEmpty()) {
                        // Accept both Name,Phone rows and number-only CSV rows.
                        val name: String
                        val phone: String
                        if (parts.size >= 2) {
                            name = parts[0].trim()
                            phone = parts[1].trim()
                        } else {
                            name = ""
                            phone = parts[0].trim()
                        }
                        if (phone.any(Char::isDigit)) { db.add(name, phone); count++ }
                    }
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
