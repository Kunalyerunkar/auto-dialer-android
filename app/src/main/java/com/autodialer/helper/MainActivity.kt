package com.autodialer.helper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var db: ContactDb
    private lateinit var listBox: LinearLayout
    private lateinit var summary: TextView
    private val csvRequest = 42
    private val permissionRequest = 41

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

    override fun onResume() { super.onResume(); if (::summary.isInitialized) refresh() }

    private fun buildScreen() {
        val outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 18); setBackgroundColor(0xFFF7F8FA.toInt()) }
        outer.addView(TextView(this).apply { text = "RingFlow"; textSize = 24f; setTextColor(0xFF172033.toInt()) })
        outer.addView(TextView(this).apply { text = "Call your approved contact list, one call at a time."; textSize = 14f; setTextColor(0xFF667085.toInt()); setPadding(0, 6, 0, 10) })
        summary = TextView(this).apply { textSize = 14f; setTextColor(0xFF344054.toInt()); setPadding(0, 10, 0, 12) }
        outer.addView(summary)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Add contact") { showAddDialog() }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(button("Import CSV") { openCsvPicker() }, LinearLayout.LayoutParams(0, -2, 1f))
        outer.addView(row)
        outer.addView(button("Start auto-dial session") { startSession() })
        outer.addView(button("Pause session") { QueueEngine.pause(this); toast("Session paused."); refresh() })
        outer.addView(button("Reset statuses") { QueueEngine.pause(this); db.resetPending(); refresh() })
        outer.addView(TextView(this).apply { text = "Calling list"; textSize = 19f; setTextColor(0xFF172033.toInt()); setPadding(0, 18, 0, 8) })
        val scroll = ScrollView(this)
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listBox)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply { text = label; setOnClickListener { action() } }

    private fun showDialPad(initialUri: Uri?) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 30, 24, 24); gravity = android.view.Gravity.CENTER_HORIZONTAL }
        root.addView(TextView(this).apply { text = "Auto Dialer"; textSize = 24f })
        val number = EditText(this).apply {
            hint = "Phone number"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setText(initialUri?.schemeSpecificPart.orEmpty())
            textSize = 22f
        }
        root.addView(number, LinearLayout.LayoutParams(-1, -2))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
        keys.chunked(3).forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEach { digit ->
                row.addView(Button(this).apply { text = digit; setOnClickListener { number.append(digit) } }, LinearLayout.LayoutParams(0, -2, 1f))
            }
            root.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(Button(this).apply { text = "Call"; setOnClickListener {
            val value = number.text.toString().trim()
            if (value.isBlank()) { toast("Enter a phone number."); return@setOnClickListener }
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                requestCallPermission(); toast("Allow phone permission and try again."); return@setOnClickListener
            }
            try { (this@MainActivity.getSystemService(TELECOM_SERVICE) as android.telecom.TelecomManager).placeCall(Uri.fromParts("tel", value, null), android.os.Bundle()) }
            catch (_: Exception) { toast("Android could not place this call.") }
        } })
        setContentView(root)
    }

    private fun requestCallPermission() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CALL_PHONE)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_PHONE_STATE)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), permissionRequest)
    }

    private fun startSession() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) { requestCallPermission(); toast("Allow phone permission, then start again."); return }
        if (db.nextPending() == null) { toast("No pending contacts. Add contacts or reset statuses."); return }
        QueueEngine.start(this)
        refresh()
    }

    private fun showAddDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        val name = EditText(this).apply { hint = "Contact name" }
        val phone = EditText(this).apply { hint = "Phone number"; inputType = android.text.InputType.TYPE_CLASS_PHONE }
        layout.addView(name); layout.addView(phone)
        AlertDialog.Builder(this).setTitle("Add contact").setView(layout).setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
            val number = phone.text.toString().trim()
            if (number.isNotBlank()) { db.add(name.text.toString().trim(), number); refresh() } else toast("Enter a phone number.")
        }.show()
    }

    private fun openCsvPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/*" }
        startActivityForResult(intent, csvRequest)
    }

    @Deprecated("Legacy picker callback retained for API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == csvRequest && resultCode == RESULT_OK) data?.data?.let { importCsv(it) }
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
            toast("Imported $count contacts."); refresh()
        } catch (_: Exception) { toast("Import failed. Save the spreadsheet as CSV UTF-8 with Name and Phone columns.") }
    }

    /** Parses one CSV row, including quoted commas and doubled quote escapes. */
    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> {
                    cell.append('"'); i++
                }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> {
                    cells.add(cell.toString()); cell.setLength(0)
                }
                else -> cell.append(ch)
            }
            i++
        }
        cells.add(cell.toString())
        return cells
    }

    private fun refresh() {
        if (!::summary.isInitialized) return
        val contacts = db.all()
        val pending = contacts.count { it.status == "Pending" }
        val calling = contacts.count { it.status == "Calling" }
        val connected = contacts.count { it.status == "Connected" }
        val notAnswered = contacts.count { it.status == "Not Answered" }
        val busy = contacts.count { it.status == "Busy" }
        val failed = contacts.count { it.status == "Failed" }
        val review = contacts.count { it.status == "Needs Review" }
        summary.text = "Total: ${contacts.size}   Pending: $pending   Calling: $calling\nConnected: $connected   Not Answered: $notAnswered   Busy: $busy   Failed: $failed   Needs Review: $review" + if (QueueEngine.isRunning(this)) "\nSession: Running" else "\nSession: Paused"
        listBox.removeAllViews()
        contacts.forEach { contact ->
            val item = TextView(this).apply {
                text = "${contact.name}\n${contact.phone}  •  ${contact.status}\nTap to update call outcome"
                textSize = 15f
                setTextColor(0xFF344054.toInt())
                setPadding(12, 12, 12, 12)
                setBackgroundColor(0xFFFFFFFF.toInt())
                setOnClickListener { showOutcomeDialog(contact) }
            }
            listBox.addView(item, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 7 })
        }
    }

    private fun showOutcomeDialog(contact: Contact) {
        val outcomes = arrayOf("Pending", "Connected", "Not Answered", "Busy", "Failed", "Needs Review")
        AlertDialog.Builder(this)
            .setTitle("Update outcome: ${contact.name}")
            .setItems(outcomes) { _, which ->
                db.updateStatus(contact.id, outcomes[which])
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
