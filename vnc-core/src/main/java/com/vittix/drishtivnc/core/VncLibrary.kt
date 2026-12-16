package com.vittix.drishtivnc.core

/** Public access to the native build information for the About screen. */
object VncLibrary {
    fun buildInfo(): String = try {
        NativeVnc.buildInfo()
    } catch (_: Throwable) {
        "unavailable"
    }
}
