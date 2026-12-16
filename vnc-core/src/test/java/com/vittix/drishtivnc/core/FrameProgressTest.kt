package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameProgressTest {

    @Test
    fun startsIncomplete() {
        val progress = FrameProgress(10, 10)
        assertFalse(progress.isComplete)
        assertEquals(0L, progress.receivedArea)
    }

    @Test
    fun emptyFirstUpdateDoesNotComplete() {
        val progress = FrameProgress(8, 6)
        assertFalse(progress.onRect(0, 0, 0, 0))
        assertFalse(progress.isComplete)
        assertEquals(0L, progress.receivedArea)

        assertTrue(progress.onRect(0, 0, 8, 6))
        assertTrue(progress.isComplete)
    }

    @Test
    fun twoHalvesCompleteOnTheSecond() {
        val progress = FrameProgress(8, 6)
        assertFalse(progress.onRect(0, 0, 8, 3))
        assertEquals(24L, progress.receivedArea)
        assertTrue(progress.onRect(0, 3, 8, 3))
        assertEquals(48L, progress.receivedArea)
    }

    @Test
    fun onlyTheCompletingCallReturnsTrue() {
        val progress = FrameProgress(4, 4)
        assertTrue(progress.onRect(0, 0, 4, 4))
        assertFalse(progress.onRect(0, 0, 4, 4))
        assertEquals(16L, progress.receivedArea)
    }

    @Test
    fun resizeResetsTheCount() {
        val progress = FrameProgress(10, 10)
        assertTrue(progress.onRect(0, 0, 10, 10))
        assertTrue(progress.isComplete)

        progress.reset(20, 20)
        assertFalse(progress.isComplete)
        assertEquals(0L, progress.receivedArea)
        assertFalse(progress.onRect(0, 0, 20, 10))
        assertTrue(progress.onRect(0, 10, 20, 10))
    }

    @Test
    fun rectanglesAreClippedToTheDesktop() {
        val progress = FrameProgress(10, 10)
        assertFalse(progress.onRect(-5, -5, 10, 10))
        assertEquals(25L, progress.receivedArea)

        assertFalse(progress.onRect(5, 5, 100, 100))
        assertEquals(50L, progress.receivedArea)

        assertTrue(progress.onRect(0, 0, 10, 10))
        assertEquals(150L, progress.receivedArea)
    }

    @Test
    fun negativeOrZeroSizesAreIgnored() {
        val progress = FrameProgress(10, 10)
        assertFalse(progress.onRect(0, 0, -1, 10))
        assertFalse(progress.onRect(0, 0, 10, 0))
        assertEquals(0L, progress.receivedArea)
    }

    @Test
    fun aZeroSizedDesktopNeverCompletes() {
        val progress = FrameProgress(0, 0)
        assertFalse(progress.onRect(0, 0, 0, 0))
        assertFalse(progress.onRect(0, 0, 1, 1))
        assertFalse(progress.isComplete)
    }

    @Test
    fun aPartialAreaDoesNotCountAsAFrame() {
        val progress = FrameProgress(100, 100)
        assertFalse(progress.onRect(0, 0, 99, 100))
        assertEquals(9900L, progress.receivedArea)
        assertFalse(progress.isComplete)
    }
}
