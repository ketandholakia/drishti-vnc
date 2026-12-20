package com.vittix.drishtivnc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** DV-03 CP-3: nested and repeated FLAG_SECURE ownership semantics (DV-RISK-004). */
class SecureFlagOwnersTest {

    @Test
    fun cp3P01_firstAcquireSetsFlag() {
        val owners = SecureFlagOwners(initiallySecure = false)
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(Any()))
        assertTrue(owners.isProtected)
    }

    @Test
    fun cp3P02_nestedAcquireKeepsFlag() {
        val owners = SecureFlagOwners(initiallySecure = false)
        val a = Any()
        val b = Any()
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(a))
        assertEquals(SecureFlagOwners.Action.NONE, owners.acquire(b))
        assertEquals(SecureFlagOwners.Action.NONE, owners.release(a))
        assertTrue(owners.isProtected)
        assertEquals(SecureFlagOwners.Action.CLEAR_FLAG, owners.release(b))
        assertFalse(owners.isProtected)
    }

    @Test
    fun cp3P03_preexistingFlagIsPreserved() {
        val owners = SecureFlagOwners(initiallySecure = true)
        val token = Any()
        assertEquals(SecureFlagOwners.Action.NONE, owners.acquire(token))
        assertEquals(SecureFlagOwners.Action.NONE, owners.release(token))
        assertFalse(owners.isProtected)
    }

    @Test
    fun cp3P04_repeatedAcquireIsIdempotent() {
        val owners = SecureFlagOwners(initiallySecure = false)
        val token = Any()
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(token))
        assertEquals(SecureFlagOwners.Action.NONE, owners.acquire(token))
        assertEquals(SecureFlagOwners.Action.CLEAR_FLAG, owners.release(token))
        assertEquals(SecureFlagOwners.Action.NONE, owners.release(token))
    }

    @Test
    fun cp3P05_releaseWithoutAcquireIsNoOp() {
        val owners = SecureFlagOwners(initiallySecure = false)
        assertEquals(SecureFlagOwners.Action.NONE, owners.release(Any()))
        assertFalse(owners.isProtected)
    }

    @Test
    fun cp3P06_reacquireAfterReleaseSetsFlagAgain() {
        val owners = SecureFlagOwners(initiallySecure = false)
        val first = Any()
        val second = Any()
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(first))
        assertEquals(SecureFlagOwners.Action.CLEAR_FLAG, owners.release(first))
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(second))
        assertEquals(SecureFlagOwners.Action.CLEAR_FLAG, owners.release(second))
    }

    @Test
    fun cp3P07_closingOneDialogDoesNotReleaseSessionToken() {
        val owners = SecureFlagOwners(initiallySecure = false)
        val session = Any()
        val dialog = Any()
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(session))
        assertEquals(SecureFlagOwners.Action.NONE, owners.acquire(dialog))
        assertEquals(SecureFlagOwners.Action.NONE, owners.release(dialog))
        assertTrue(owners.isProtected)
        assertEquals(SecureFlagOwners.Action.CLEAR_FLAG, owners.release(session))
    }

    @Test
    fun cp3P08_concurrentAcquireReleaseLeavesConsistentState() {
        val owners = SecureFlagOwners(initiallySecure = false)
        val threads = 8
        val iterations = 200
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        val errors = AtomicInteger(0)
        repeat(threads) {
            Thread {
                try {
                    start.await(2, TimeUnit.SECONDS)
                    repeat(iterations) {
                        val token = Any()
                        owners.acquire(token)
                        owners.release(token)
                    }
                } catch (_: Throwable) {
                    errors.incrementAndGet()
                } finally {
                    done.countDown()
                }
            }.start()
        }
        start.countDown()
        assertTrue(done.await(5, TimeUnit.SECONDS))
        assertEquals(0, errors.get())
        assertFalse(owners.isProtected)
        assertEquals(SecureFlagOwners.Action.SET_FLAG, owners.acquire(Any()))
    }
}
