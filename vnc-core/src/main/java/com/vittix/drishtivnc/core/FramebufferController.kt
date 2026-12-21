package com.vittix.drishtivnc.core

/**
 * Owns the published framebuffer reference, its dimensions and generation.
 * Generic over the frame type so the resize/failure contract is testable on
 * the JVM without Android Bitmap stubs; VncSession binds it to Bitmap.
 *
 * All state transitions happen under [lock]. Allocation runs outside the lock
 * so a slow or failing allocation never blocks rendering; the previous frame
 * stays published until the replacement is known to be valid.
 */
class FramebufferController<T>(
    private val lock: Any,
    private val recycle: (T) -> Unit,
) {
    @Volatile
    var width: Int = 0
        private set

    @Volatile
    var height: Int = 0
        private set

    @Volatile
    var generation: Long = 0
        private set

    /** Once set, no frame is accepted and no further allocation is attempted. */
    @Volatile
    var terminalFailure: Boolean = false
        private set

    private var frame: T? = null

    sealed interface ResizeOutcome<out T> {
        data object Unchanged : ResizeOutcome<Nothing>
        data class Resized<T>(val oldFrame: T?) : ResizeOutcome<T>
        data class Rejected(val reason: String) : ResizeOutcome<Nothing>
        data class AllocationFailed(val reason: String) : ResizeOutcome<Nothing>
    }

    fun resize(width: Int, height: Int, allocate: (Int, Int) -> T?): ResizeOutcome<T> {
        if (terminalFailure) return ResizeOutcome.Rejected("framebuffer failure is terminal")
        when (val check = FramebufferLimits.validate(width, height)) {
            is FramebufferLimits.DimensionCheck.Rejected -> {
                markTerminal()
                return ResizeOutcome.Rejected(check.reason)
            }
            is FramebufferLimits.DimensionCheck.Valid -> Unit
        }
        synchronized(lock) {
            if (terminalFailure) return ResizeOutcome.Rejected("framebuffer failure is terminal")
            if (width == this.width && height == this.height && frame != null) {
                return ResizeOutcome.Unchanged
            }
        }
        val fresh: T? = try {
            allocate(width, height)
        } catch (oom: OutOfMemoryError) {
            synchronized(lock) { terminalFailure = true }
            return ResizeOutcome.AllocationFailed(
                "Could not allocate a ${width}x$height framebuffer: out of memory",
            )
        } catch (e: RuntimeException) {
            synchronized(lock) { terminalFailure = true }
            return ResizeOutcome.AllocationFailed(
                "Could not allocate a ${width}x$height framebuffer: ${e.message ?: e.javaClass.simpleName}",
            )
        }
        if (fresh == null) {
            synchronized(lock) { terminalFailure = true }
            return ResizeOutcome.AllocationFailed(
                "Could not allocate a ${width}x$height framebuffer: allocator returned null",
            )
        }
        synchronized(lock) {
            if (terminalFailure) {
                recycleQuietly(fresh)
                return ResizeOutcome.Rejected("framebuffer failure is terminal")
            }
            val old = frame
            frame = fresh
            this.width = width
            this.height = height
            generation++
            return ResizeOutcome.Resized(old)
        }
    }

    fun recycleFrame(frame: T?) {
        if (frame == null) return
        synchronized(lock) { recycleQuietly(frame) }
    }

    /** Runs [block] with the current frame and dimensions under [lock]. */
    fun <R> withFrame(block: (T, Int, Int) -> R): R? = synchronized(lock) {
        val current = frame ?: return null
        if (width <= 0 || height <= 0) return null
        block(current, width, height)
    }

    /** Atomically drops the current frame and resets dimensions; returns the old frame. */
    fun dropFrame(): T? = synchronized(lock) {
        val old = frame
        frame = null
        width = 0
        height = 0
        old
    }

    fun markTerminal() {
        terminalFailure = true
    }

    private fun recycleQuietly(target: T) {
        try {
            recycle(target)
        } catch (_: Throwable) {
        }
    }
}
