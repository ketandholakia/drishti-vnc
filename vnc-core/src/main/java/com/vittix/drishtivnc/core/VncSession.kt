package com.vittix.drishtivnc.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class VncConfig(val host: String, val port: Int)

sealed interface VncEvent {
    data object Connected : VncEvent

    /**
     * The bounding box of the rectangles decoded in one server update. Pixel
     * data has already been copied into the Bitmap when this arrives.
     */
    data class FramebufferUpdated(val rect: Rect) : VncEvent

    data class DesktopResized(val width: Int, val height: Int) : VncEvent
    data class Error(val message: String) : VncEvent
    data object Disconnected : VncEvent
}

/**
 * One RFB session. LibVNCClient runs on its own thread; this object turns its
 * callbacks into a [Flow] of [VncEvent]s and owns the ARGB Bitmap that the UI
 * draws from.
 *
 * Call [start] once, collect [events] from one collector, and call [close]
 * after [VncEvent.Disconnected] (or to force a disconnect). Native callbacks
 * are coalesced to at most one [VncEvent.FramebufferUpdated] per server update,
 * so a fast server cannot flood the collector.
 *
 * The native framebuffer is freed inside the native thread on every exit path;
 * the Bitmap is recycled here after the native thread has been joined.
 */
class VncSession(
    private val config: VncConfig,
    private val passwordProvider: () -> CharArray?,
    private val onAuthenticationRequired: () -> Unit = {},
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
    private var rectPixels = IntArray(0)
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

    fun start() {
        if (closed.get()) return
        val created = try {
            NativeVnc.create(this, config.host, config.port)
        } catch (_: Throwable) {
            0L
        }
        if (created == 0L) {
            reportError("Could not allocate the native VNC session")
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
            if (!closed.get()) reportError("Could not start the native VNC thread")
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
        val h = synchronized(nativeLock) { handle.getAndSet(0L) }
        if (h != 0L) {
            try {
                NativeVnc.disconnect(h)
            } catch (_: Throwable) {
            }
        }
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

    /** Draws a source rectangle of the remote desktop into the given canvas. */
    fun draw(canvas: Canvas, src: Rect, dst: RectF): Boolean = synchronized(frameLock) {
        val bmp = bitmap
        if (bmp == null) {
            false
        } else {
            canvas.drawBitmap(bmp, src, dst, null)
            true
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
            reportError("Could not allocate a ${width}x$height framebuffer: ${t.message}")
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
                if (rectPixels.size < rw * rh) rectPixels = IntArray(rw * rh)
                // The native framebuffer is only valid during this callback.
                val copied = NativeVnc.copyRect(handle.get(), left, top, rw, rh, rectPixels)
                if (copied <= 0) return
                bmp.setPixels(rectPixels, 0, rw, left, top, rw, rh)
                completed = progress.onRect(left, top, rw, rh)

                val rect = Rect(left, top, right, bottom)
                val current = pendingDirty
                pendingDirty = if (current == null) rect else Rect(current).apply { union(rect) }
            }
        } catch (t: Throwable) {
            reportError("Framebuffer copy failed: ${t.message}")
            return
        }
        if (completed) _firstFrameReady.value = true
    }

    override fun onFrameFinished() {
        val dirty = synchronized(frameLock) {
            val current = pendingDirty
            pendingDirty = null
            current
        }
        if (dirty != null) {
            channel.trySend(VncEvent.FramebufferUpdated(dirty))
        }
    }

    override fun onError(message: String) {
        reportError(message)
    }

    override fun onDisconnected() {
        releaseFrameBuffer()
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

    private fun reportError(message: String) {
        _firstFrameReady.value = false
        channel.trySend(VncEvent.Error(message))
    }

    private fun releaseFrameBuffer() {
        synchronized(frameLock) {
            val old = bitmap
            bitmap = null
            old?.recycle()
            rectPixels = IntArray(0)
            pendingDirty = null
            width = 0
            height = 0
        }
    }
}
