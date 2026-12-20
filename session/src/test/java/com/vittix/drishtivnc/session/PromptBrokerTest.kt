package com.vittix.drishtivnc.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PromptBrokerTest {

    @Test
    fun requestBlocksUntilSupplyReturnsValue() {
        val broker = PromptBroker(5)
        var result: Any? = null
        val thread = Thread { result = broker.request() }
        thread.start()
        Thread.sleep(30)
        broker.supply("answer")
        thread.join(2000)
        assertEquals("answer", result)
    }

    @Test
    fun timeoutClearsPendingStateAndRejectsLateSupply() {
        val broker = PromptBroker(0)
        assertNull(broker.request())
        org.junit.Assert.assertFalse(broker.supply("late"))
        assertNull(broker.request())
    }

    @Test
    fun supplyBeforeArmIsRejected() {
        val broker = PromptBroker(0)
        org.junit.Assert.assertFalse(broker.supply("early"))
        assertNull(broker.request())
    }

    @Test
    fun cancelWakesRequestWithNull() {
        val broker = PromptBroker(5)
        val done = CountDownLatch(1)
        var result: Any? = "not-null"
        Thread {
            result = broker.request()
            done.countDown()
        }.start()
        Thread.sleep(30)
        broker.cancel()
        assertTrue(done.await(2, TimeUnit.SECONDS))
        assertNull(result)
    }
}
