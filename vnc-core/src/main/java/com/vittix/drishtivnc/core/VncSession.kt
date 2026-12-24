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
import kotlinx.coroutines.flow.flow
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
    SSH_KEY_FAILED,
    TRANSPORT_CONSENT_DENIED;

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
open class VncSession(
    private val config: VncConfig,
    private val passwordProvider: () -> CharArray?,
    private val onAuthenticationRequired: () -> Unit = {},
    private val onCancel: () -> Unit = {},
    private val certificateVerifier: (ServerCertificate) -> CertificateAnswer = { CertificateAnswer.Accept },
    /**
     * Asked once per connection when the security policy prefers encryption but
     * the server offered only an unencrypted authentication scheme. Return true
     * to continue over plaintext. A null handler or any exception denies the
     * connection (fail closed) before credentials are sent.
     */
    private val unencryptedTransportConsent: ((UnencryptedTransportRequest) -> Boolean)? = null,
    /**
     * Bitmap allocation seam. The default calls Bitmap.createBitmap; tests
     * inject deterministic success/failure without exhausting device memory.
     */
    private val frameAllocator: (Int, Int) -> Bitmap? = { w, h ->
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    },
) : NativeCallbacks {

    /** Describes the plaintext transport awaiting explicit consent. */
    data class UnencryptedTransportRequest(
        val host: String,
        val port: Int,
        val tlsHost: String,
    )

    private val channel = SessionEvents()

    /** Single-consumer event stream; the native thread only ever offers events. */
    open val events: Flow<VncEvent> = channel.events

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
    private val frames = FramebufferController<Bitmap>(frameLock) { it.recycle() }
    private var pendingDirty: Rect? = null
    private val progress = FrameProgress()

    val width: Int get() = frames.width

    val height: Int get() = frames.height

    private val _firstFrameReady = MutableStateFlow(false)

    /** True once the whole desktop area has actually been received. */
    open val firstFrameReady: StateFlow<Boolean> = _firstFrameReady.asStateFlow()

    private val _cursor = MutableStateFlow<RemoteCursor?>(null)

    /** Latest server cursor shape, or null to use the local overlay fallback. */
    val cursor: StateFlow<RemoteCursor?> = _cursor.asStateFlow()

    private val certificateFailure = java.util.concurrent.atomic.AtomicReference<CertificateAnswer.Reject?>(null)
    private val transportRejected = java.util.concurrent.atomic.AtomicBoolean(false)

    open fun start() {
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
    open fun close() {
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

    open fun sendPointer(x: Int, y: Int, buttonMask: Int) {
        synchronized(nativeLock) {
            val h = handle.get()
            if (h != 0L) NativeVnc.sendPointer(h, x, y, buttonMask)
        }
    }

    open fun sendKey(keysym: Int, down: Boolean) {
        synchronized(nativeLock) {
            val h = handle.get()
            if (h != 0L) NativeVnc.sendKey(h, keysym, down)
        }
    }

    /** Sends clipboard text to the server, replacing non-Latin-1 characters with '?'. */
    open fun sendCutText(text: String) {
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
    fun drawFrame(canvas: Canvas, matrix: Matrix, paint: Paint): Boolean =
        frames.withFrame { bmp, _, _ ->
            canvas.drawBitmap(bmp, matrix, paint)
            true
        } ?: false

    /** Legacy software-canvas draw, kept for the old test screen until it is replaced. */
    fun draw(canvas: Canvas, src: Rect, dst: RectF): Boolean =
        frames.withFrame { bmp, _, _ ->
            canvas.drawBitmap(bmp, src, dst, null)
            true
        } ?: false

    /** Snapshots a scaled copy of the live frame; the caller owns and recycles the preview. */
    open fun captureThumbnailPreview(maxWidth: Int = 160, maxHeight: Int = 100): Bitmap? =
        frames.withFrame { bmp, bw, bh ->
            if (bw <= 0 || bh <= 0) return@withFrame null
            val scale = minOf(maxWidth.toFloat() / bw, maxHeight.toFloat() / bh, 1f)
            val w = (bw * scale).toInt().coerceAtLeast(1)
            val h = (bh * scale).toInt().coerceAtLeast(1)
            try {
                Bitmap.createScaledBitmap(bmp, w, h, true)
            } catch (_: Throwable) {
                null
            }
        }

    /** Encodes and recycles a preview produced by [captureThumbnailPreview]. */
    open fun encodeThumbnailPng(preview: Bitmap?, quality: Int = 70): ByteArray? {
        if (preview == null) return null
        return try {
            val out = ByteArrayOutputStream()
            if (preview.compress(Bitmap.CompressFormat.PNG, quality, out)) out.toByteArray() else null
        } catch (_: Throwable) {
            null
        } finally {
            try {
                preview.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Snapshots the preview while the session is live and returns a deferred PNG
     * encoder, so compression runs after native shutdown rather than delaying it.
     */
    open fun prepareThumbnailEncoder(
        maxWidth: Int = 160,
        maxHeight: Int = 100,
        quality: Int = 70,
    ): (() -> ByteArray?)? {
        val preview = captureThumbnailPreview(maxWidth, maxHeight) ?: return null
        return { encodeThumbnailPng(preview, quality) }
    }

    /** Encodes a small PNG of the current frame for the connection list thumbnail, or null. */
    open fun makeThumbnailPng(maxWidth: Int = 160, maxHeight: Int = 100, quality: Int = 70): ByteArray? =
        encodeThumbnailPng(captureThumbnailPreview(maxWidth, maxHeight), quality)

    fun nativeBuildInfo(): String = try {
        NativeVnc.buildInfo()
    } catch (_: Throwable) {
        "unknown"
    }

    // ---- NativeCallbacks: always on the LibVNCClient thread -----------------

    override fun onConnected() {
        channel.offer(VncEvent.Connected)
    }

    override fun onDesktopResized(width: Int, height: Int) {
        if (closed.get()) return
        if (width <= 0 || height <= 0) {
            frames.markTerminal()
            reportError(VncErrorKind.PROTOCOL, "Rejected framebuffer ${width}x$height: invalid dimensions")
            return
        }
        when (val outcome = frames.resize(width, height, frameAllocator)) {
            FramebufferController.ResizeOutcome.Unchanged -> return
            is FramebufferController.ResizeOutcome.Resized -> {
                synchronized(frameLock) {
                    pendingDirty = null
                    progress.reset(width, height)
                    _firstFrameReady.value = false
                }
                channel.offer(VncEvent.DesktopResized(width, height))
            }
            is FramebufferController.ResizeOutcome.Rejected -> {
                reportError(VncErrorKind.PROTOCOL, "Rejected framebuffer ${width}x$height: ${outcome.reason}")
            }
            is FramebufferController.ResizeOutcome.AllocationFailed -> {
                reportError(VncErrorKind.UNKNOWN, outcome.reason)
            }
        }
    }

    override fun onFramebufferUpdated(x: Int, y: Int, w: Int, h: Int) {
        if (w <= 0 || h <= 0 || frames.terminalFailure || closed.get()) return
        val dw = width
        val dh = height
        if (dw <= 0 || dh <= 0) return
        // Reject out-of-bounds or overflowed rectangles before touching pixels.
        val rect = FramebufferLimits.validateRect(dw, dh, x, y, w, h) ?: return

        var completed = false
        try {
            synchronized(frameLock) {
                if (frames.terminalFailure) return
                // C copies just this dirty rectangle into the locked Bitmap.
                val copied = frames.withFrame { bmp, cw, ch ->
                    if (cw != dw || ch != dh) {
                        0
                    } else {
                        NativeVnc.renderRect(handle.get(), bmp, rect.x, rect.y, rect.width, rect.height)
                    }
                } ?: return
                if (copied <= 0) return
                // No prepareToDraw() here: it re-uploads the whole Bitmap for every
                // rectangle. The hardware canvas uploads it once when it is drawn.
                completed = progress.onRect(rect.x, rect.y, rect.width, rect.height)

                val dirty = Rect(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height)
                val current = pendingDirty
                pendingDirty = if (current == null) dirty else Rect(current).apply { union(dirty) }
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
            channel.offer(VncEvent.FramebufferUpdated(dirty, now))
        }
    }

    override fun onError(kind: Int, message: String) {
        val certReject = certificateFailure.getAndSet(null)
        if (certReject != null) {
            reportError(certReject.kind, certReject.message)
        } else if (transportRejected.get()) {
            reportError(VncErrorKind.TRANSPORT_CONSENT_DENIED, "Unencrypted connection was not approved")
        } else {
            reportError(VncErrorKind.fromOrdinal(kind), message)
        }
    }

    override fun onUnencryptedTransportRequested(): Boolean {
        val handler = unencryptedTransportConsent ?: run {
            transportRejected.set(true)
            return false
        }
        val accepted = try {
            handler(UnencryptedTransportRequest(config.host, config.port, config.tlsHost))
        } catch (_: Throwable) {
            false
        }
        if (!accepted) transportRejected.set(true)
        return accepted
    }

    override fun onSecurityChanged(state: Int, ard: Boolean) {
        channel.offer(VncEvent.SecurityChanged(VncSecurityState.fromOrdinal(state), ard))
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
        channel.offer(VncEvent.ServerCutText(ClipboardText.fromLatin1(data)))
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
            channel.offer(VncEvent.Disconnected)
        }
    }

    override fun onPasswordRequested(): String? {
        // The returned String cannot be erased (immutable JVM String); the owned
        // CharArray is always zeroed here, including on exceptional exits.
        val chars = try {
            onAuthenticationRequired()
            passwordProvider()
        } catch (_: Throwable) {
            null
        }
        if (chars == null) return null
        try {
            return String(chars)
        } finally {
            chars.fill('\u0000')
        }
    }

    private fun reportError(kind: VncErrorKind, message: String) {
        _firstFrameReady.value = false
        channel.offer(VncEvent.Error(kind, message))
    }

    private fun releaseFrameBuffer() {
        synchronized(frameLock) {
            val old = frames.dropFrame()
            frames.recycleFrame(old)
            pendingDirty = null
        }
    }
}

/**
 * Non-blocking event mailbox for native callbacks (which cannot suspend).
 *
 * All queue state and wakeup signaling happen under [lock], so:
 * - Lifecycle/terminal events ([VncEvent.Connected], [VncEvent.SecurityChanged],
 *   [VncEvent.Error], [VncEvent.Disconnected]) are never evicted by frame bursts.
 * - Replaceable events are coalesced so memory stays bounded even if the collector stalls:
 *   - [VncEvent.FramebufferUpdated]: at most 1 pending per resize epoch (max 2 in queue).
 *   - [VncEvent.DesktopResized]: at most 1 pending (latest wins; replacing a pending
 *     resize also drops obsolete queued resize/frame entries).
 *   - [VncEvent.ServerCutText]: at most 1 pending (latest wins; avoids unbounded 1 MiB strings).
 *   - [VncEvent.SecurityChanged]: at most 1 pending (latest wins).
 *   - [VncEvent.Connected]: at most 1 pending.
 *   - [VncEvent.Disconnected]: at most 1 pending (never dropped while open).
 *   - [VncEvent.Error]: the first [MAX_QUEUED_ERRORS] - 1 errors are retained so the
 *     root-cause error reaches [SessionStateMachine.fail]; the last slot always holds the
 *     most recent error, so a terminal failure is not lost after early diagnostics.
 * - [framePending] is updated atomically with queue insertion/removal, so closed/failed
 *   offers or collector cancellation cannot leave it stuck.
 */
internal class SessionEvents {
    private val lock = Any()
    private val queue = ArrayDeque<VncEvent>()
    private val wake = Channel<Unit>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private var closed = false
    private var framePending = false
    private var connectedQueued = false
    private var disconnectedQueued = false
    private var securityQueued = false
    private var clipboardQueued = false
    private var resizeQueued = false
    private var queuedErrorCount = 0

    val events: Flow<VncEvent> = flow {
        while (true) {
            val next = poll()
            if (next != null) {
                emit(next)
                continue
            }
            if (isClosed()) break
            val signal = wake.receiveCatching()
            if (signal.isClosed && isEmpty()) break
        }
    }

    /** Enqueues [event] without blocking. Returns true if the event was added to the queue. */
    fun offer(event: VncEvent): Boolean {
        synchronized(lock) {
            if (closed) return false
            when (event) {
                is VncEvent.FramebufferUpdated -> {
                    // The bitmap already contains subsequent updates when the renderer redraws.
                    if (framePending) return false
                    framePending = true
                    queue.addLast(event)
                }
                is VncEvent.DesktopResized -> {
                    if (resizeQueued) {
                        queue.removeAll { it is VncEvent.DesktopResized || it is VncEvent.FramebufferUpdated }
                    }
                    resizeQueued = true
                    framePending = false
                    queue.addLast(event)
                }
                is VncEvent.ServerCutText -> {
                    if (clipboardQueued) queue.removeAll { it is VncEvent.ServerCutText }
                    clipboardQueued = true
                    queue.addLast(event)
                }
                is VncEvent.SecurityChanged -> {
                    if (securityQueued) queue.removeAll { it is VncEvent.SecurityChanged }
                    securityQueued = true
                    queue.addLast(event)
                }
                VncEvent.Connected -> {
                    if (connectedQueued) return false
                    connectedQueued = true
                    queue.addLast(event)
                }
                VncEvent.Disconnected -> {
                    if (disconnectedQueued) return false
                    disconnectedQueued = true
                    queue.addLast(event)
                }
                is VncEvent.Error -> {
                    if (queuedErrorCount >= MAX_QUEUED_ERRORS) {
                        val lastErrorIndex = queue.indexOfLast { it is VncEvent.Error }
                        if (lastErrorIndex >= 0) queue[lastErrorIndex] = event
                    } else {
                        queuedErrorCount++
                        queue.addLast(event)
                    }
                }
            }
            wake.trySend(Unit)
            return true
        }
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            wake.close()
        }
    }

    internal fun pendingCount(): Int = synchronized(lock) { queue.size }

    internal fun isFramePending(): Boolean = synchronized(lock) { framePending }

    private fun poll(): VncEvent? = synchronized(lock) {
        val next = queue.removeFirstOrNull() ?: return null
        when (next) {
            is VncEvent.FramebufferUpdated -> {
                if (queue.none { it is VncEvent.FramebufferUpdated }) {
                    framePending = false
                }
            }
            is VncEvent.DesktopResized -> resizeQueued = false
            is VncEvent.ServerCutText -> clipboardQueued = false
            is VncEvent.SecurityChanged -> securityQueued = false
            VncEvent.Connected -> connectedQueued = false
            VncEvent.Disconnected -> disconnectedQueued = false
            is VncEvent.Error -> queuedErrorCount = (queuedErrorCount - 1).coerceAtLeast(0)
        }
        next
    }

    private fun isClosed(): Boolean = synchronized(lock) { closed }

    private fun isEmpty(): Boolean = synchronized(lock) { queue.isEmpty() }

    companion object {
        const val MAX_QUEUED_ERRORS = 16
    }
}
