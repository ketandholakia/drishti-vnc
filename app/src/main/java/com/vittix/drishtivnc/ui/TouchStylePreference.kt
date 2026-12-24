package com.vittix.drishtivnc.ui

import android.content.Context
import androidx.core.content.edit
import com.vittix.drishtivnc.input.TouchStyle

/** Remembers the last chosen touch style for all sessions. */
internal class TouchStylePreference(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("session_input", Context.MODE_PRIVATE)

    var style: TouchStyle
        get() = TouchStyle.entries.firstOrNull { it.name == preferences.getString(KEY, null) } ?: TouchStyle.TOUCHPAD
        set(value) = preferences.edit { putString(KEY, value.name) }

    private companion object {
        const val KEY = "touch_style"
    }
}
