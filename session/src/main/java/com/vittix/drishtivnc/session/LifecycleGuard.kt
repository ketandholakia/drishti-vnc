package com.vittix.drishtivnc.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Owns the background grace period: one delayed disconnect while the
 * application stays in the background with a live session. Extracted from
 * [SessionViewModel] (formerly the `backgroundJob` field).
 *
 * The guard is clock-driven through the calling scope, so tests advance
 * virtual time instead of sleeping. [cancel] must be called on disconnect and
 * on ViewModel teardown; leaving the background before the grace period
 * elapses also cancels the pending disconnect.
 */
internal class LifecycleGuard(
    private val isSessionActive: () -> Boolean,
    private val onGraceElapsed: () -> Unit,
) {
    private var job: Job? = null

    /** True between [onBackgrounded] and the matching [onForegrounded]. */
    var inBackground: Boolean = false
        private set

    /**
     * Records the background transition. A live session schedules exactly one
     * grace-period callback; repeated background events restart the timer
     * instead of stacking a second one.
     */
    fun onBackgrounded(scope: CoroutineScope, gracePeriodMs: Long) {
        inBackground = true
        if (!isSessionActive()) return
        job?.cancel()
        job = scope.launch {
            delay(gracePeriodMs)
            job = null
            if (inBackground && isSessionActive()) {
                onGraceElapsed()
            }
        }
    }

    /** Cancels the pending disconnect; the foreground state takes over again. */
    fun onForegrounded() {
        inBackground = false
        cancel()
    }

    /** Cancels any pending grace-period callback. Safe to call repeatedly. */
    fun cancel() {
        job?.cancel()
        job = null
    }
}
