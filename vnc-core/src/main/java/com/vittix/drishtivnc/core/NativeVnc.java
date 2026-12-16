package com.vittix.drishtivnc.core;

/**
 * Static JNI entry points.  This class is package-private on purpose: Kotlin
 * callers use {@link com.vittix.drishtivnc.core.VncSession}.
 */
final class NativeVnc {

    static {
        System.loadLibrary("vncclient");
    }

    private NativeVnc() {
    }

    /** Returns 0 if the native session could not be allocated. */
    static native long create(NativeCallbacks callbacks, String host, int port);

    /**
     * Starts the session thread. Must be called after the handle has been
     * stored, so callbacks can call copyRect. Returns false if the thread
     * could not be created; the caller must still disconnect the handle.
     */
    static native boolean start(long handle);

    static native void sendPointer(long handle, int x, int y, int buttonMask);

    static native void sendKey(long handle, int keysym, boolean down);

    /** Signals the session thread and waits for it to exit. Call once per handle. */
    static native void disconnect(long handle);

    /**
     * Copies a dirty rectangle out of the native framebuffer as opaque ARGB
     * ints.  Must be called from the native callback thread.  Returns the
     * number of pixels written, or 0 if there is no framebuffer.
     */
    static native int copyRect(long handle, int x, int y, int w, int h, int[] out);

    static native String buildInfo();
}
