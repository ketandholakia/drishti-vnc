package com.vittix.drishtivnc.session

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PasswordBrokerTest {

    @Test
    fun requestBlocksUntilSupplyReturnsSameChars() {
        val broker = PasswordBroker()
        var result: CharArray? = null
        val thread = Thread { result = broker.request() }
        thread.start()
        Thread.sleep(50)
        broker.supply("secret".toCharArray())
        thread.join(2000)
        assertArrayEquals("secret".toCharArray(), result)
    }

    @Test
    fun supplyBeforeRequestIsReturnedImmediately() {
        val broker = PasswordBroker()
        broker.supply("early".toCharArray())
        val done = CountDownLatch(1)
        var result: CharArray? = null
        Thread {
            result = broker.request()
            done.countDown()
        }.start()
        assertTrue(done.await(2, TimeUnit.SECONDS))
        assertArrayEquals("early".toCharArray(), result)
    }

    @Test
    fun cancelWakesBlockedRequestWithNull() {
        val broker = PasswordBroker(60)
        var result: CharArray? = charArrayOf('x')
        val thread = Thread { result = broker.request() }
        thread.start()
        Thread.sleep(50)
        broker.cancel()
        thread.join(2000)
        assertNull(result)
    }

    @Test
    fun requestTimesOutWithoutPassword() {
        val broker = PasswordBroker(0)
        assertNull(broker.request())
    }

    @Test
    fun duplicateSupplyKeepsFirstAnswerAndClearsSecond() {
        val broker = PasswordBroker()
        val second = "second".toCharArray()
        assertTrue(broker.supply("first".toCharArray()))
        org.junit.Assert.assertFalse(broker.supply(second))
        assertArrayEquals(charArrayOf('\u0000', '\u0000', '\u0000', '\u0000', '\u0000', '\u0000'), second)
        assertArrayEquals("first".toCharArray(), broker.request())
    }

    @Test
    fun supplyAfterCancelIsIgnored() {
        val broker = PasswordBroker()
        broker.cancel()
        val late = "late".toCharArray()
        org.junit.Assert.assertFalse(broker.supply(late))
        assertArrayEquals(charArrayOf('\u0000', '\u0000', '\u0000', '\u0000'), late)
        assertNull(broker.request())
    }

    @Test
    fun supplyAfterTimeoutIsIgnored() {
        val broker = PasswordBroker(0)
        assertNull(broker.request())
        val late = "late".toCharArray()
        org.junit.Assert.assertFalse(broker.supply(late))
        assertArrayEquals(charArrayOf('\u0000', '\u0000', '\u0000', '\u0000'), late)
        assertNull(broker.request())
    }
}
