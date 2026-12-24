package com.vittix.drishtivnc.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.graphics.RectF
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.vittix.drishtivnc.core.RemoteCursor
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.input.ExternalMouseController
import com.vittix.drishtivnc.input.HardwareKeyDispatcher
import com.vittix.drishtivnc.input.HoverDeltaTracker
import com.vittix.drishtivnc.input.InputKeyAction
import com.vittix.drishtivnc.input.InputSink
import com.vittix.drishtivnc.input.TouchStyle
import com.vittix.drishtivnc.input.TouchpadController
import com.vittix.drishtivnc.input.TouchpadListener
import com.vittix.drishtivnc.session.FrameInvalidation
import com.vittix.drishtivnc.session.SessionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws the remote framebuffer on a SurfaceView using a hardware canvas and a
 * Matrix (the GPU scales; pixels are never rescaled on the CPU). Frames are
 * redrawn only when the ViewModel reports an invalidation or the view moves.
 * Touch input goes through [TouchpadController]; the remote pointer position
 * is drawn on top.
 */
class RemoteSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), SurfaceHolder.Callback, TouchpadListener {

    interface ZoomModeListener {
        fun onZoomModeChanged(fit: Boolean)
    }

    var zoomModeListener: ZoomModeListener? = null

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pointerOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.BLACK
    }
    private val pointerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.WHITE
    }
    private val pointerPressed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(150, 255, 80, 80)
    }
    private val matrix = Matrix()
    private val handler = Handler(Looper.getMainLooper())

    private var viewModel: SessionViewModel? = null
    private var session: VncSession? = null
    private var observeJobs: List<Job> = emptyList()
    private var observeScope: CoroutineScope? = null
    private var cursorJob: Job? = null

    private var surfaceReady = false
    private var remoteWidth = 0
    private var remoteHeight = 0
    private var viewWidth = 0
    private var viewHeight = 0
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var fitMode = true
    private var renderPosted = false
    private var pendingUpdateNanos = 0L

    private val touchpad = TouchpadController(
        this,
        tapSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        doubleTapSlopPx = DOUBLE_TAP_SLOP_DP * resources.displayMetrics.density,
    )
    private val followMargin = FOLLOW_MARGIN_DP * resources.displayMetrics.density

    /** Whether fingers move a pointer or act where they touch. */
    var touchStyle: TouchStyle by touchpad::style
    private var longPressRunnable: Runnable? = null

    private val inputSink = object : InputSink {
        override fun sendKey(keysym: Int, down: Boolean) {
            session?.sendKey(keysym, down)
        }

        override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
            session?.sendPointer(x, y, buttonMask)
        }
    }
    private val keyDispatcher = HardwareKeyDispatcher { if (session != null) inputSink else null }
    private val externalMouse = ExternalMouseController({ if (session != null) inputSink else null })
    private val hoverTracker = HoverDeltaTracker()

    // Perf counters, logged under the "DrishtiPerf" tag.
    private var windowStartNanos = System.nanoTime()
    private var windowFrames = 0
    private var latencySumMs = 0.0
    private var latencyMaxMs = 0.0
    private var latencyCount = 0
    @Volatile
    private var frameTotal = 0L
    @Volatile
    private var windowLatencySum = 0.0
    private var windowLatencyMax = 0.0
    private var windowLatencyCount = 0

    init {
        holder.addCallback(this)
        holder.setFormat(PixelFormat.RGBA_8888)
        isClickable = true
        isFocusable = true
        isFocusableInTouchMode = true
        setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) keyDispatcher.releaseAll()
        }
    }

    fun bind(viewModel: SessionViewModel) {
        if (this.viewModel === viewModel && observeJobs.isNotEmpty()) return
        this.viewModel = viewModel
        stopObserving()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        observeScope = scope
        observeJobs = listOf(
            scope.launch {
                viewModel.invalidation.collect { inv ->
                    if (inv != null) onInvalidation(inv)
                }
            },
            scope.launch {
                viewModel.activeSession.collect { s -> setSession(s) }
            },
        )
    }

    fun setSession(newSession: VncSession?) {
        if (session === newSession) return
        if (session != null) {
            keyDispatcher.releaseAll()
            externalMouse.reset()
            hoverTracker.reset()
        }
        session = newSession
        pendingUpdateNanos = 0L
        cursorJob?.cancel()
        cursorJob = null
        if (newSession == null) {
            touchpad.cancel()
        } else {
            cursorJob = observeScope?.launch {
                newSession.cursor.collect { scheduleRender() }
            }
        }
        scheduleRender()
    }

    private fun stopObserving() {
        observeJobs.forEach { it.cancel() }
        observeJobs = emptyList()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        val vm = viewModel
        if (vm != null && observeJobs.isEmpty()) bind(vm)
    }

    override fun onDetachedFromWindow() {
        keyDispatcher.releaseAll()
        externalMouse.reset()
        cancelLongPressCallback()
        observeJobs.forEach { it.cancel() }
        observeJobs = emptyList()
        cursorJob?.cancel()
        cursorJob = null
        observeScope?.cancel()
        observeScope = null
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun onInvalidation(inv: FrameInvalidation) {
        val vm = viewModel
        if (vm != null) vm.consumeInvalidation(inv)
        if (pendingUpdateNanos == 0L) pendingUpdateNanos = inv.receivedNanos
        scheduleRender()
    }

    // ---- Surface lifecycle ---------------------------------------------------

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        scheduleRender()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceReady = true
        scheduleRender()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
    }

    // ---- Renderer ------------------------------------------------------------

    fun scheduleRender() {
        if (renderPosted) return
        renderPosted = true
        handler.post {
            renderPosted = false
            render()
        }
    }

    private fun render() {
        val s = session ?: return
        if (!surfaceReady) return
        val rw = s.width
        val rh = s.height
        if (rw <= 0 || rh <= 0) return
        val vw = width
        val vh = height
        if (vw <= 0 || vh <= 0) return

        if (rw != remoteWidth || rh != remoteHeight) {
            val firstDesktop = remoteWidth == 0
            remoteWidth = rw
            remoteHeight = rh
            touchpad.setDesktop(rw, rh)
            // Start in the middle, like a real pointer, not in a corner.
            if (firstDesktop) touchpad.setPosition(rw / 2f, rh / 2f)
            externalMouse.setDesktop(rw, rh)
            if (fitMode) computeFit(vw, vh) else clampOffsets(vw, vh)
        } else if (vw != viewWidth || vh != viewHeight) {
            if (fitMode) computeFit(vw, vh) else clampOffsets(vw, vh)
        } else if (fitMode) {
            computeFit(vw, vh)
        }
        viewWidth = vw
        viewHeight = vh
        updateTouchpadState()
        matrix.setScale(scale, scale)
        matrix.postTranslate(offsetX, offsetY)

        val canvas: Canvas = try {
            holder.surface.lockHardwareCanvas()
        } catch (_: Throwable) {
            return
        }
        var drew = false
        try {
            canvas.drawColor(Color.BLACK)
            drew = s.drawFrame(canvas, matrix, paint)
            if (drew) {
                val cursor = s.cursor.value
                if (cursor != null) drawServerCursor(canvas, cursor) else drawRemotePointer(canvas)
            }
        } finally {
            try {
                holder.surface.unlockCanvasAndPost(canvas)
            } catch (_: Throwable) {
            }
        }
        if (drew) recordFrame()
    }

    private fun computeFit(vw: Int, vh: Int) {
        if (remoteWidth <= 0 || remoteHeight <= 0 || vw <= 0 || vh <= 0) return
        scale = min(vw.toFloat() / remoteWidth, vh.toFloat() / remoteHeight)
        offsetX = (vw - remoteWidth * scale) / 2f
        offsetY = (vh - remoteHeight * scale) / 2f
    }

    private fun fitScale(): Float {
        if (remoteWidth <= 0 || remoteHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return 1f
        return min(viewWidth.toFloat() / remoteWidth, viewHeight.toFloat() / remoteHeight)
    }

    private fun clampOffsets(vw: Int = viewWidth, vh: Int = viewHeight) {
        if (remoteWidth <= 0 || remoteHeight <= 0 || vw <= 0 || vh <= 0) return
        val sw = remoteWidth * scale
        val sh = remoteHeight * scale
        offsetX = if (sw <= vw) (vw - sw) / 2f else offsetX.coerceIn(vw - sw, 0f)
        offsetY = if (sh <= vh) (vh - sh) / 2f else offsetY.coerceIn(vh - sh, 0f)
    }

    /**
     * Tells the gesture logic whether the desktop is currently larger than the
     * viewport (so two-finger drag pans) or fits (so two-finger drag scrolls).
     */
    private fun updateTouchpadState() {
        touchpad.viewportScale = scale
        touchpad.viewportOffsetX = offsetX
        touchpad.viewportOffsetY = offsetY
        externalMouse.viewportScale = scale
        touchpad.canPan = remoteWidth > 0 && remoteHeight > 0 &&
            viewWidth > 0 && viewHeight > 0 &&
            (remoteWidth * scale > viewWidth + 0.5f || remoteHeight * scale > viewHeight + 0.5f)
    }

    fun toggleFit() {
        fitMode = !fitMode
        if (fitMode) {
            computeFit(viewWidth, viewHeight)
        } else {
            val old = scale
            scale = 1f
            val cx = viewWidth / 2f
            val cy = viewHeight / 2f
            offsetX = cx - (cx - offsetX) * (scale / old)
            offsetY = cy - (cy - offsetY) * (scale / old)
            clampOffsets()
        }
        updateTouchpadState()
        zoomModeListener?.onZoomModeChanged(fitMode)
        scheduleRender()
    }

    /** Total frames drawn since construction; used by the perf test to prove frames arrived. */
    val renderedFrameCount: Long get() = frameTotal

    /** Sends explicit scroll-wheel notches (see [TouchpadController.scrollNotches]). */
    fun scrollNotches(dx: Int, dy: Int) {
        touchpad.scrollNotches(dx, dy)
    }

    /** Snapshot of the render Matrix's current geometry for observability/tests. */
    fun transformSnapshot(): TransformSnapshot =
        TransformSnapshot(scale, offsetX, offsetY, fitMode, touchpad.canPan, viewWidth, viewHeight)

    data class TransformSnapshot(
        val scale: Float,
        val offsetX: Float,
        val offsetY: Float,
        val fitMode: Boolean,
        val canPan: Boolean,
        val viewWidth: Int,
        val viewHeight: Int,
    )

    private fun drawRemotePointer(canvas: Canvas) {
        if (remoteWidth <= 0 || remoteHeight <= 0) return
        val px = offsetX + touchpad.pointerX * scale
        val py = offsetY + touchpad.pointerY * scale
        val radius = 14f
        if (touchpad.buttonMask != 0) {
            canvas.drawCircle(px, py, radius * 0.6f, pointerPressed)
        }
        canvas.drawCircle(px, py, radius, pointerOutline)
        canvas.drawCircle(px, py, radius, pointerStroke)
        canvas.drawCircle(px, py, 2.5f, pointerStroke)
    }

    private fun drawServerCursor(canvas: Canvas, cursor: RemoteCursor) {
        if (remoteWidth <= 0 || remoteHeight <= 0) return
        val left = offsetX + (touchpad.pointerX - cursor.hotX) * scale
        val top = offsetY + (touchpad.pointerY - cursor.hotY) * scale
        val dst = RectF(
            left,
            top,
            left + cursor.width * scale,
            top + cursor.height * scale,
        )
        canvas.drawBitmap(cursor.bitmap, null, dst, paint)
    }

    private fun recordFrame() {
        val now = System.nanoTime()
        frameTotal++
        windowFrames++
        val updateNanos = pendingUpdateNanos
        pendingUpdateNanos = 0L
        var latencyMs = 0.0
        if (updateNanos != 0L) {
            latencyMs = (now - updateNanos) / 1_000_000.0
            if (latencyMs < 0) latencyMs = 0.0
            latencySumMs += latencyMs
            latencyCount++
            if (latencyMs > latencyMaxMs) latencyMaxMs = latencyMs
            windowLatencySum += latencyMs
            windowLatencyCount++
            if (latencyMs > windowLatencyMax) windowLatencyMax = latencyMs
        }
        val elapsed = (now - windowStartNanos) / 1_000_000_000.0
        val fps = if (elapsed > 0.001) windowFrames / elapsed else 0.0
        Log.d(
            "DrishtiPerf",
            String.format(Locale.US, "frame=%d update_to_screen=%.2fms fps=%.1f", frameTotal, latencyMs, fps),
        )
        if (elapsed >= 1.0) {
            val avg = if (windowLatencyCount > 0) windowLatencySum / windowLatencyCount else 0.0
            Log.i(
                "DrishtiPerf",
                String.format(
                    Locale.US,
                    "fps=%.1f frames=%d update_to_screen avg=%.2fms max=%.2fms (n=%d)",
                    fps, windowFrames, avg, windowLatencyMax, windowLatencyCount,
                ),
            )
            windowStartNanos = now
            windowFrames = 0
            windowLatencySum = 0.0
            windowLatencyMax = 0.0
            windowLatencyCount = 0
        }
    }

    // ---- TouchpadListener ----------------------------------------------------

    override fun sendPointer(x: Int, y: Int, buttonMask: Int) {
        session?.sendPointer(x, y, buttonMask)
        if (touchpad.style == TouchStyle.TOUCHPAD) followPointer(x, y)
    }

    /** Pans the zoomed view just enough to keep the pointer visible. */
    private fun followPointer(x: Int, y: Int) {
        if (!touchpad.canPan) return
        offsetX = TouchpadController.followOffset(offsetX, x.toFloat(), scale, viewWidth, remoteWidth, followMargin)
        offsetY = TouchpadController.followOffset(offsetY, y.toFloat(), scale, viewHeight, remoteHeight, followMargin)
        updateTouchpadState()
        scheduleRender()
    }

    override fun zoomBy(factor: Float, focusX: Float, focusY: Float) {
        if (remoteWidth <= 0 || remoteHeight <= 0 || factor <= 0f) return
        fitMode = false
        val minScale = fitScale().coerceAtMost(1f)
        val newScale = (scale * factor).coerceIn(minScale, MAX_SCALE)
        val applied = newScale / scale
        offsetX = focusX - (focusX - offsetX) * applied
        offsetY = focusY - (focusY - offsetY) * applied
        scale = newScale
        clampOffsets()
        updateTouchpadState()
        zoomModeListener?.onZoomModeChanged(false)
        scheduleRender()
    }

    override fun panBy(dx: Float, dy: Float) {
        offsetX += dx
        offsetY += dy
        clampOffsets()
        updateTouchpadState()
        scheduleRender()
    }

    // ---- Touch handling ------------------------------------------------------

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (session == null || !surfaceReady) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) requestFocus()
        if (event.source and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE) {
            if (externalMouse.onMouseEvent(0f, 0f, event.buttonState)) scheduleRender()
            return true
        }
        val now = event.eventTime
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val id = event.getPointerId(0)
                touchpad.down(id, event.x, event.y, now)
                scheduleLongPress()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelLongPressCallback()
                val i = event.actionIndex
                touchpad.down(event.getPointerId(i), event.getX(i), event.getY(i), now)
            }
            MotionEvent.ACTION_MOVE -> {
                val positions = ArrayList<TouchpadController.PointerPosition>(event.pointerCount)
                for (i in 0 until event.pointerCount) {
                    positions += TouchpadController.PointerPosition(
                        event.getPointerId(i), event.getX(i), event.getY(i),
                    )
                }
                touchpad.moveAll(positions, now)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val i = event.actionIndex
                touchpad.up(event.getPointerId(i), event.getX(i), event.getY(i), now)
            }
            MotionEvent.ACTION_UP -> {
                cancelLongPressCallback()
                touchpad.up(event.getPointerId(0), event.x, event.y, now)
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelLongPressCallback()
                touchpad.cancel()
            }
        }
        scheduleRender()
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (session != null &&
            keyDispatcher.onKeyEvent(keyCode, event.metaState, InputKeyAction.DOWN, event.repeatCount)
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (session != null && keyDispatcher.onKeyEvent(keyCode, event.metaState, InputKeyAction.UP)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (session == null || !surfaceReady) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER -> {
                hoverTracker.reset()
                hoverTracker.deltaFor(event.x, event.y, 0f, 0f)
                return true
            }
            MotionEvent.ACTION_HOVER_MOVE -> {
                val delta = hoverTracker.deltaFor(
                    event.x,
                    event.y,
                    event.getAxisValue(MotionEvent.AXIS_RELATIVE_X),
                    event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y),
                )
                if (delta != null &&
                    externalMouse.onMouseEvent(delta.first, delta.second, event.buttonState)
                ) {
                    scheduleRender()
                }
                return true
            }
            MotionEvent.ACTION_SCROLL -> {
                val horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
                val vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (externalMouse.onScroll(horizontal, vertical)) scheduleRender()
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun scheduleLongPress() {
        cancelLongPressCallback()
        val runnable = Runnable {
            longPressRunnable = null
            if (touchpad.onLongPressTimeout()) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            scheduleRender()
        }
        longPressRunnable = runnable
        handler.postDelayed(runnable, TouchpadController.LONG_PRESS_MS)
    }

    private fun cancelLongPressCallback() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
    }

    companion object {
        private const val MAX_SCALE = 8f
        private const val DOUBLE_TAP_SLOP_DP = 48f
        private const val FOLLOW_MARGIN_DP = 64f
    }
}
