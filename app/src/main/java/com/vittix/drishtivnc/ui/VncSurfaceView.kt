package com.vittix.drishtivnc.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.vittix.drishtivnc.session.SessionState
import com.vittix.drishtivnc.session.SessionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Draws the remote framebuffer, redrawing only the rectangle the ViewModel
 * reports as dirty (a bounding box of all rectangles received since the last
 * frame was painted). The bitmap is letterboxed and taps are mapped back to
 * remote coordinates.
 *
 * LibVNCClient's button-1 mask is 1 (rfbButton1Mask).
 */
class VncSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var viewModel: SessionViewModel? = null
    private var dirtyJob: Job? = null
    private var surfaceReady = false

    private var lastRemoteWidth = 0
    private var lastRemoteHeight = 0
    private var lastViewWidth = 0
    private var lastViewHeight = 0

    private var pointerDown = false

    init {
        holder.addCallback(this)
        // The remote framebuffer is 32-bit ARGB; keep the surface 32-bit too.
        holder.setFormat(PixelFormat.RGBA_8888)
        isClickable = true
        isFocusable = true
    }

    /** Starts observing the ViewModel; safe to call repeatedly. */
    fun bind(viewModel: SessionViewModel) {
        if (this.viewModel === viewModel) return
        this.viewModel = viewModel
        dirtyJob?.cancel()
        dirtyJob = scope.launch {
            viewModel.dirty.collect { dirty ->
                if (dirty != null) draw(dirty, forceFull = false)
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        redrawAll()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceReady = true
        redrawAll()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
    }

    override fun onDetachedFromWindow() {
        dirtyJob?.cancel()
        scope.cancel()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val vm = viewModel ?: return false
        if (vm.state.value !is SessionState.Running) return false
        val session = vm.activeSession.value ?: return false
        if (!surfaceReady) return false

        val rw = session.width
        val rh = session.height
        if (rw <= 0 || rh <= 0) return false

        val geometry = geometry(rw, rh) ?: return false
        val x = ((event.x - geometry.offsetX) / geometry.scale)
            .toInt().coerceIn(0, rw - 1)
        val y = ((event.y - geometry.offsetY) / geometry.scale)
            .toInt().coerceIn(0, rh - 1)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pointerDown = true
                session.sendPointer(x, y, BUTTON1)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (pointerDown) session.sendPointer(x, y, BUTTON1)
                return true
            }

            MotionEvent.ACTION_UP -> {
                session.sendPointer(x, y, 0)
                pointerDown = false
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (pointerDown) session.sendPointer(x, y, 0)
                pointerDown = false
                return true
            }
        }
        return false
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun redrawAll() {
        if (!surfaceReady) return
        val vm = viewModel ?: return
        val session = vm.activeSession.value ?: return
        val rw = session.width
        val rh = session.height
        if (rw <= 0 || rh <= 0) return
        draw(Rect(0, 0, rw, rh), forceFull = true)
    }

    private fun draw(dirty: Rect, forceFull: Boolean) {
        if (!surfaceReady) return
        val vm = viewModel ?: return
        val session = vm.activeSession.value ?: return

        val rw = session.width
        val rh = session.height
        if (rw <= 0 || rh <= 0) return
        val viewWidth = width
        val viewHeight = height
        if (viewWidth <= 0 || viewHeight <= 0) return

        val geometry = geometry(rw, rh) ?: return
        val geometryChanged = rw != lastRemoteWidth || rh != lastRemoteHeight ||
            viewWidth != lastViewWidth || viewHeight != lastViewHeight
        val full = forceFull || geometryChanged

        val source = if (full) Rect(0, 0, rw, rh) else Rect(dirty)
        if (!full && !source.intersect(0, 0, rw, rh)) {
            vm.consumeDirty(dirty)
            return
        }

        val destination = RectF(
            geometry.offsetX + source.left * geometry.scale,
            geometry.offsetY + source.top * geometry.scale,
            geometry.offsetX + source.right * geometry.scale,
            geometry.offsetY + source.bottom * geometry.scale,
        )

        val canvas = try {
            holder.lockCanvas()
        } catch (_: Throwable) {
            null
        } ?: return

        try {
            if (full) canvas.drawColor(Color.BLACK)
            session.draw(canvas, source, destination)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }

        lastRemoteWidth = rw
        lastRemoteHeight = rh
        lastViewWidth = viewWidth
        lastViewHeight = viewHeight
        vm.consumeDirty(dirty)
    }

    private fun geometry(remoteWidth: Int, remoteHeight: Int): Geometry? {
        val viewWidth = width
        val viewHeight = height
        if (viewWidth <= 0 || viewHeight <= 0) return null
        val scale = min(
            viewWidth.toFloat() / remoteWidth,
            viewHeight.toFloat() / remoteHeight,
        )
        if (scale <= 0f) return null
        return Geometry(
            scale = scale,
            offsetX = (viewWidth - remoteWidth * scale) / 2f,
            offsetY = (viewHeight - remoteHeight * scale) / 2f,
        )
    }

    private data class Geometry(val scale: Float, val offsetX: Float, val offsetY: Float)

    private companion object {
        const val BUTTON1 = 1
    }
}
