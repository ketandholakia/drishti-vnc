package com.vittix.drishtivnc.ui

/**
 * Ownership bookkeeping for one window's FLAG_SECURE protection.
 *
 * Pure Kotlin (no Android types) so the ownership rules are directly unit
 * testable; [ScreenPrivacy] executes the returned [Action] on the UI thread.
 *
 * - Protection is active while at least one token is held.
 * - A flag that was already set before the first token (owned by another
 *   component) is never cleared by this registry.
 * - [acquire] and [release] are idempotent per token.
 */
class SecureFlagOwners(initiallySecure: Boolean) {
    enum class Action { SET_FLAG, CLEAR_FLAG, NONE }

    private val tokens = HashSet<Any>()
    private val initiallySecure = initiallySecure
    private var addedByUs = false

    val isProtected: Boolean
        get() = synchronized(this) { tokens.isNotEmpty() }

    fun acquire(token: Any): Action = synchronized(this) {
        val added = tokens.add(token)
        if (added && tokens.size == 1 && !initiallySecure) {
            addedByUs = true
            Action.SET_FLAG
        } else {
            Action.NONE
        }
    }

    fun release(token: Any): Action = synchronized(this) {
        val removed = tokens.remove(token)
        if (!removed) {
            Action.NONE
        } else if (tokens.isEmpty() && addedByUs) {
            addedByUs = false
            Action.CLEAR_FLAG
        } else {
            Action.NONE
        }
    }
}
