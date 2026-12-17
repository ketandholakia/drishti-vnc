package com.vittix.drishtivnc.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Connection settings; quality numbers are 0..9 for LibVNCClient's Tight JPEG quality and zlib level. */
data class VncConfig(
    val host: String,
    val port: Int,
    val jpegQuality: Int = 6,
    val compressLevel: Int = 5,
    /** LibVNCClient appData.encodingsString; first supported encoding wins. */
    val encodings: String = DEFAULT_ENCODINGS,
    val securityPolicy: SecurityPolicy = SecurityPolicy.PREFER_ENCRYPTED,
    /** Username for ARD / VeNCrypt Plain credentials; VncAuth ignores it. */
    val username: String = "",
    /** Hostname used to validate the server certificate (the original VNC host, even through an SSH tunnel). */
    val tlsHost: String = host,
) {
    companion object {
        const val DEFAULT_ENCODINGS = "tight zrle hextile copyrect raw"
    }
}

/** Must stay in sync with the DVNC_ERR_* constants in native/src/vnc_jni.c. */
enum class VncErrorKind {
    UNKNOWN,
    AUTH_FAILED,
    CONNECTION_REFUSED,
    UNREACHABLE,
    PROTOCOL,
    ENCRYPTION_REQUIRED,
    TLS_FAILED,
    CERTIFICATE_REJECTED,
    CERTIFICATE_CHANGED,
    SSH_AUTH_FAILED,
    SSH_HOST_KEY_CHANGED,
    SSH_FORWARD_REFUSED,
    SSH_CONNECTION_FAILED,
    SSH_KEY_FAILED;

    companion object {
        fun fromOrdinal(ordinal: Int): VncErrorKind = entries.getOrElse(ordinal) { UNKNOWN }
    }
}

sealed interface VncEvent {
    data object Connected : VncEvent

    /**
     * The bounding box of the rectangles decoded in one server update. Pixel
     * data has already been copied into the Bitmap when this arrives.
     * [receivedNanos] is a System.nanoTime() stamp taken when the update was
     * fully decoded, for update-to-screen latency measurements.
     */
    data class FramebufferUpdated(val rect: Rect, val receivedNanos: Long) : VncEvent

    data class DesktopResized(val width: Int, val height: Int) : VncEvent
    data class Error(val kind: VncErrorKind, val message: String) : VncEvent
    data class SecurityChanged(val state: VncSecurityState, val ard: Boolean) : VncEvent
    data class ServerCutText(val text: String) : VncEvent
    data object Disconnected : VncEvent
}

/** A server-provided cursor shape, drawn locally at the touchpad pointer position. */
data class RemoteCursor(
    val hotX: Int,
    val hotY: Int,
    val width: Int,
    val height: Int,
    val bitmap: Bitmap,
)

/**
 * One RFB session. LibVNCClient runs on its own thread; this object turns its
 * callbacks into a [Flow] of [VncEvent]s and owns the ARGB Bitmap that the
 * renderer draws from (in C, straight into the locked Bitmap pixels).
 *
 * [passwordProvider] is called on the native thread when the server asks for a
 * password. It may block until the UI supplies one (see PasswordBroker); [onCancel]
 * is invoked from [close] so a blocked provider can be released before joining.
 */
class VncSession(
    private val config: VncConfig,
    private val passwordProvider: () -> CharArray?,
    private val onAuthenticationRequired: () -> Unit = {},
    private val onCancel: () -> Unit = {},
    private val certificateVerifier: (ServerCertificate) -> CertificateAnswer = { CertificateAnswer.Accept },
) : NativeCallbacks {

    private val channel = Channel<VncEvent>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Single-consumer event stream; the native thread only ever offers events. */
    val events: Flow<VncEvent> = channel.receiveAsFlow()

    /**
     * Guards the JNI handle. Disconnect is only called after the handle has
     * been cleared here, so no send can be in flight when native memory is
     * released.
     */
    private val nativeLock = Any()
    private val handle = AtomicLong(0L)
    private val closed = AtomicBoolean(false)
    private val disconnectedSent = AtomicBoolean(false)

    private val frameLock = Any()
    private var bitmap: Bitmap? = null
    private var pendingDirty: Rect? = null
    private val progress = FrameProgress()

    @Volatile
    var width: Int = 0
        private set

    @Volatile
    var height: Int = 0
        private set

    private val _firstFrameReady = MutableStateFlow(false)

    /** True once the whole desktop area has actually been received. */
    val firstFrameReady: StateFlow<Boolean> = _firstFrameReady.asStateFlow()

    private val _cursor = MutableStateFlow<RemoteCursor?>(null)

    /** Latest server cursor shape, or null to use the local overlay fallback. */
    val cursor: StateFlow<RemoteCursor?> = _cursor.asStateFlow()

    private val certificateFailure = java.util.concurrent.atomic.AtomicReference<CertificateAnswer.Reject?>(null)

    fun start() {
        if (closed.get()) return
        val created = try {
            NativeVnc.create(
                this, config.host, config.port,
                config.jpegQuality.coerceIn(0, 9), config.compressLevel.coerceIn(0, 9),
                config.encodings, config.securityPolicy.nativeValue, config.username,
            )
        } catch (_: Throwable) {
            0L
        }
        if (created == 0L) {
            reportError(VncErrorKind.UNKNOWN, "Could not allocate the native VNC session")
            return
        }

        var started = false
        synchronized(nativeLock) {
            if (!closed.get()) {
                handle.set(created)
                started = try {
                    NativeVnc.start(created)
                } catch (_: Throwable) {
                    false
                }
                if (!started) handle.set(0L)
            }
        }

        if (!started) {
            // Frees the native session; no thread was created.
            try {
                NativeVnc.disconnect(created)
            } catch (_: Throwable) {
            }
            if (!closed.get()) reportError(VncErrorKind.UNKNOWN, "Could not start the native VNC thread")
            return
        }

        if (closed.get()) {
            val stale = synchronized(nativeLock) { handle.getAndSet(0L) }
            if (stale != 0L) {
                try {
                    NativeVnc.disconnect(stale)
                } catch (_: Throwable) {
                }
            }
        }
    }

    /** Signals the native thread, waits for it to exit, then frees the Bitmap. */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            onCancel()
        } catch (_: Throwable) {
        }
        val h = synchronized(nativeLock) { handle.getAndSet(0L) }
        if (h != 0L) {
            try {
                NativeVnc.disconnect(h)
            } catch (_: Throwable) {
            }
        }
        _cursor.value = null
        releaseFrameBuffer()
        channel.close()
    }

    fun sendPointer(x: Int, y: Int, buttonMask: Int) {
        synchronized(nativeLock) {
            val h = handle.get()
            if (h != 0L) NativeVnc.sendPointer(h, x, y, buttonMask)
        }
    }

    fun sendKey(keysym: Int, down: Boolean) {
        synchronized(nativeLock) {
            val h = handle.get()
            if (h != 0L) NativeVnc.sendKey(h, keysym, down)
        }
    }

    /** Sends clipboard text to the server, replacing non-Latin-1 characters with '?'. */
    fun sendCutText(text: String) {
        val bytes = ClipboardText.toLatin1(text)
        synchronized(nativeLock) {
            val h = handle.get()
            if (h != 0L) NativeVnc.sendCutText(h, bytes)
        }
    }

    /**
     * Draws the whole remote framebuffer into [canvas] using [matrix] (scale
     * and pan) so the GPU does the scaling. Returns false when there is no
     * frame yet.
     */
    fun drawFrame(canvas: Canvas, matrix: Matrix, paint: Paint): Boolean = synchronized(frameLock) {
        val bmp = bitmap
        if (bmp == null) {
            false
        } else {
            canvas.drawBitmap(bmp, matrix, paint)
            true
        }
    }

    /** Legacy software-canvas draw, kept for the old test screen until it is replaced. */
    fun draw(canvas: Canvas, src: Rect, dst: RectF): Boolean = synchronized(frameLock) {
        val bmp = bitmap
        if (bmp == null) {
            false
        } else {
            canvas.drawBitmap(bmp, src, dst, null)
            true
        }
    }

    /** Encodes a small PNG of the current frame for the connection list thumbnail, or null. */
    fun makeThumbnailPng(maxWidth: Int = 160, maxHeight: Int = 100, quality: Int = 70): ByteArray? {
        val preview: Bitmap = synchronized(frameLock) {
            val bmp = bitmap ?: return null
            val scale = minOf(maxWidth.toFloat() / bmp.width, maxHeight.toFloat() / bmp.height, 1f)
            val w = (bmp.width * scale).toInt().coerceAtLeast(1)
            val h = (bmp.height * scale).toInt().coerceAtLeast(1)
            try {
                Bitmap.createScaledBitmap(bmp, w, h, true)
            } catch (_: Throwable) {
                return null
            }
        }
        return try {
            val out = ByteArrayOutputStream()
            if (preview.compress(Bitmap.CompressFormat.PNG, quality, out)) out.toByteArray() else null
        } catch (_: Throwable) {
            null
        } finally {
            preview.recycle()
        }
    }

    fun nativeBuildInfo(): String = try {
        NativeVnc.buildInfo()
    } catch (_: Throwable) {
        "unknown"
    }

    // ---- NativeCallbacks: always on the LibVNCClient thread -----------------

    override fun onConnected() {
        channel.trySend(VncEvent.Connected)
    }

    override fun onDesktopResized(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        try {
            synchronized(frameLock) {
                if (width == this.width && height == this.height && bitmap != null) return
                val fresh = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val old = bitmap
                bitmap = fresh
                old?.recycle()
                this.width = width
                this.height = height
                pendingDirty = null
                progress.reset(width, height)
                _firstFrameReady.value = false
            }
        } catch (t: Throwable) {
            reportError(VncErrorKind.UNKNOWN, "Could not allocate a ${width}x$height framebuffer: ${t.message}")
            return
        }
        channel.trySend(VncEvent.DesktopResized(width, height))
    }

    override fun onFramebufferUpdated(x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val dw = width
        val dh = height
        if (dw <= 0 || dh <= 0) return

        val left = x.coerceIn(0, dw)
        val top = y.coerceIn(0, dh)
        val right = (x + w).coerceIn(left, dw)
        val bottom = (y + h).coerceIn(top, dh)
        val rw = right - left
        val rh = bottom - top
        if (rw <= 0 || rh <= 0) return

        var completed = false
        try {
            synchronized(frameLock) {
                val bmp = bitmap ?: return
                // C copies just this dirty rectangle into the locked Bitmap.
                val copied = NativeVnc.renderRect(handle.get(), bmp, left, top, rw, rh)
                if (copied <= 0) return
                bmp.prepareToDraw()
                completed = progress.onRect(left, top, rw, rh)

                val rect = Rect(left, top, right, bottom)
                val current = pendingDirty
                pendingDirty = if (current == null) rect else Rect(current).apply { union(rect) }
            }
        } catch (t: Throwable) {
            reportError(VncErrorKind.UNKNOWN, "Framebuffer copy failed: ${t.message}")
            return
        }
        if (completed) _firstFrameReady.value = true
    }

    override fun onFrameFinished() {
        val now = System.nanoTime()
        val dirty = synchronized(frameLock) {
            val current = pendingDirty
            pendingDirty = null
            current
        }
        if (dirty != null) {
            channel.trySend(VncEvent.FramebufferUpdated(dirty, now))
        }
    }

    override fun onError(kind: Int, message: String) {
        val certReject = certificateFailure.getAndSet(null)
        if (certReject != null) {
            reportError(certReject.kind, certReject.message)
        } else {
            reportError(VncErrorKind.fromOrdinal(kind), message)
        }
    }

    override fun onSecurityChanged(state: Int, ard: Boolean) {
        channel.trySend(VncEvent.SecurityChanged(VncSecurityState.fromOrdinal(state), ard))
    }

    override fun onCursorShape(hotX: Int, hotY: Int, width: Int, height: Int, argb: IntArray) {
        if (width <= 0 || height <= 0 || argb.size < width * height) return
        try {
            val bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)
            _cursor.value = RemoteCursor(hotX, hotY, width, height, bitmap)
        } catch (_: Throwable) {
        }
    }

    override fun onServerCutText(data: ByteArray) {
        channel.trySend(VncEvent.ServerCutText(ClipboardText.fromLatin1(data)))
    }

    override fun onCertificateRequested(leafDer: ByteArray, chainDer: Array<ByteArray>): Boolean {
        val cert = ServerCertificate.parse(leafDer, chainDer)
        if (cert == null) {
            certificateFailure.set(
                CertificateAnswer.Reject(VncErrorKind.CERTIFICATE_REJECTED, "Could not parse the server certificate"),
            )
            return false
        }
        val answer = try {
            certificateVerifier(cert)
        } catch (_: Throwable) {
            CertificateAnswer.Reject(VncErrorKind.CERTIFICATE_REJECTED, "Could not verify the server certificate")
        }
        if (answer is CertificateAnswer.Reject) {
            certificateFailure.set(answer)
            return false
        }
        return true
    }

    override fun onDisconnected() {
        // The Bitmap is kept until close() so the last frame can still be
        // snapshotted for the connection thumbnail.
        _firstFrameReady.value = false
        if (disconnectedSent.compareAndSet(false, true)) {
            channel.trySend(VncEvent.Disconnected)
        }
    }

    override fun onPasswordRequested(): String? {
        return try {
            onAuthenticationRequired()
            val chars = passwordProvider()
            if (chars == null) null else String(chars)
        } catch (_: Throwable) {
            null
        }
    }

    private fun reportError(kind: VncErrorKind, message: String) {
        _firstFrameReady.value = false
        channel.trySend(VncEvent.Error(kind, message))
    }

    private fun releaseFrameBuffer() {
        synchronized(frameLock) {
            val old = bitmap
            bitmap = null
            old?.recycle()
            pendingDirty = null
            width = 0
            height = 0
        }
    }
}
