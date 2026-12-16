package com.vittix.drishtivnc.data

import android.content.Context

/** Small, synchronous preferences store for the connection form. */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("drishti_vnc", Context.MODE_PRIVATE)

    fun loadHost(): String = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST

    fun loadPort(): Int = prefs.getInt(KEY_PORT, DEFAULT_PORT)

    fun save(host: String, port: Int) {
        prefs.edit().putString(KEY_HOST, host).putInt(KEY_PORT, port).apply()
    }

    companion object {
        const val DEFAULT_HOST = "10.0.2.2"
        const val DEFAULT_PORT = 5900
        private const val KEY_HOST = "host"
        private const val KEY_PORT = "port"
    }
}
