package com.autodialer.helper

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ContactDb(context: Context) : SQLiteOpenHelper(context, "autocall.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE contacts (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, phone TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'Pending')")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("UPDATE contacts SET status='Pending' WHERE status='Calling'")
        if (oldVersion < 3) db.execSQL("UPDATE contacts SET status='Needs Review' WHERE status='Attempted'")
    }

    fun add(name: String, phone: String) {
        val values = ContentValues().apply {
            put("name", name.ifBlank { "Unknown" })
            put("phone", phone.trim())
            put("status", "Pending")
        }
        writableDatabase.insert("contacts", null, values)
    }

    fun all(): List<Contact> {
        val result = mutableListOf<Contact>()
        readableDatabase.rawQuery("SELECT id,name,phone,status FROM contacts ORDER BY id", null).use { c ->
            while (c.moveToNext()) result.add(Contact(c.getLong(0), c.getString(1), c.getString(2), c.getString(3)))
        }
        return result
    }

    fun nextPending(): Contact? = all().firstOrNull { it.status == "Pending" }

    fun updateStatus(id: Long, status: String) {
        val values = ContentValues().apply { put("status", status) }
        writableDatabase.update("contacts", values, "id=?", arrayOf(id.toString()))
    }

    fun delete(id: Long) { writableDatabase.delete("contacts", "id=?", arrayOf(id.toString())) }

    fun resetPending() { writableDatabase.execSQL("UPDATE contacts SET status='Pending'") }
    fun clearAll() { writableDatabase.delete("contacts", null, null) }
}
