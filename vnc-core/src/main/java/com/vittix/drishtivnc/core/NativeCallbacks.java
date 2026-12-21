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

    /**
     * Called during the TLS handshake for an X.509 server certificate.
     * Returns true to accept the certificate and continue connecting.
     * Blocks the native thread until the user/trust store decides.
     */
    boolean onCertificateRequested(byte[] leafDer, byte[][] chainDer);

    /**
     * Called before authentication when the configured security policy prefers
     * encryption but the server negotiated an unencrypted scheme. No password or
     * session data has been sent yet. Returns true to allow plaintext transport;
     * false (also the default when no handler is installed) cancels the connect.
     */
    boolean onUnencryptedTransportRequested();

    /** state is a VncSecurityState ordinal; ard is true for Apple ARD security type 30. */
    void onSecurityChanged(int state, boolean ard);

    /** Server cursor shape as ARGB pixels (0x00000000 for transparent). */
    void onCursorShape(int hotX, int hotY, int width, int height, int[] argb);

    /** Server-to-client cut text (Latin-1 bytes). */
    void onServerCutText(byte[] data);
}
