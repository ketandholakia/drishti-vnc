package com.vittix.drishtivnc.core;

/**
 * Callbacks invoked on the single native LibVNCClient thread. Every method
 * must return quickly; the native framebuffer is only valid while
 * {@link #onFramebufferUpdated} is running.
 */
public interface NativeCallbacks {

    void onConnected();

    /**
     * One decoded rectangle. The caller must copy it out of the native
     * framebuffer before returning.
     */
    void onFramebufferUpdated(int x, int y, int w, int h);

    /** One server framebuffer update message has been fully decoded. */
    void onFrameFinished();

    void onDesktopResized(int width, int height);

    /** kind is one of the VncErrorKind ordinals; message is the server/client text. */
    void onError(int kind, String message);

    void onDisconnected();

    /** Return the password for this connection attempt, or null to abort. */
    String onPasswordRequested();
}
