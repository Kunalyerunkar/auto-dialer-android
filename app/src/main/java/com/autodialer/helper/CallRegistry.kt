package com.autodialer.helper

import android.telecom.Call

/** Tracks every Telecom call; devices can briefly expose more than one call (for example call waiting). */
object CallRegistry {
    private val calls = LinkedHashSet<Call>()
    @Volatile private var latest: Call? = null

    @Synchronized fun add(call: Call) {
        calls.add(call)
        latest = call
    }

    @Synchronized fun remove(call: Call) {
        calls.remove(call)
        if (latest === call) latest = calls.lastOrNull()
    }

    @Synchronized fun get(): Call? = latest
    @Synchronized fun hasCall(): Boolean = calls.isNotEmpty()
}
