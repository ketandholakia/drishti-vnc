package com.vittix.drishtivnc.core;

import android.graphics.Bitmap;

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

    /**
     * Returns 0 if the native session could not be allocated.
     * jpegQuality and compressLevel are 0..9 (Tight/JPEG quality, zlib level);
     * encodings is LibVNCClient's space-separated encoding preference list;
     * securityPolicy is the SecurityPolicy.nativeValue (0 allow, 1 prefer, 2
     * encrypted only); username is used by ARD/Plain credentials.
     */
    static native long create(NativeCallbacks callbacks, String host, int port,
                              int jpegQuality, int compressLevel, String encodings,
                              int securityPolicy, String username);

    /**
     * Starts the session thread. Must be called after the handle has been
     * stored, so callbacks can call renderRect. Returns false if the thread
     * could not be created; the caller must still disconnect the handle.
     */
    static native boolean start(long handle);

    static native void sendPointer(long handle, int x, int y, int buttonMask);

    static native void sendKey(long handle, int keysym, boolean down);

    /** Sends Latin-1 cut text bytes to the server. */
    static native void sendCutText(long handle, byte[] data);

    /** Signals the session thread and waits for it to exit. Call once per handle. */
    static native void disconnect(long handle);

    /**
     * Copies one dirty rectangle from the native framebuffer straight into a
     * mutable ARGB_8888 Bitmap (locked with AndroidBitmap_lockPixels) in C.
     * No pixel data crosses JNI. Must be called from the native callback
     * thread while the framebuffer is valid. Returns the pixel count copied,
     * or 0 on failure.
     */
    static native int renderRect(long handle, Bitmap bitmap, int x, int y, int w, int h);

    static native String buildInfo();
}
