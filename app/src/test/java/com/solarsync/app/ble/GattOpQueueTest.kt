package com.solarsync.app.ble

import org.junit.Assert.*
import org.junit.Test

class GattOpQueueTest {

    private data class Op(val kind: String, val char: String)

    private val write6001 = Op("write", "6001")
    private val cccd6002 = Op("cccd", "6002")
    private val mtu = Op("mtu", "")

    @Test fun runsOneOperationAtATime() {
        val q = GattOpQueue<Op>()
        q.add(cccd6002)
        q.add(write6001)
        assertEquals(cccd6002, q.takeNext()!!.op)
        assertNull("busy until the first completes", q.takeNext())
        assertTrue(q.complete { it == cccd6002 })
        assertEquals(write6001, q.takeNext()!!.op)
    }

    @Test fun lateCallbackAfterTimeoutDoesNotFreeTheNextOperation() {
        val q = GattOpQueue<Op>()
        q.add(cccd6002)
        q.add(write6001)
        q.add(mtu)
        val first = q.takeNext()!!
        assertTrue(q.timeOut(first.token))
        assertEquals(write6001, q.takeNext()!!.op)
        // The timed-out descriptor write answers late: it must not free the write in flight.
        assertFalse(q.complete { it.kind == "cccd" && it.char == "6002" })
        assertNull("still one operation in flight", q.takeNext())
        assertTrue(q.complete { it.kind == "write" && it.char == "6001" })
        assertEquals(mtu, q.takeNext()!!.op)
    }

    @Test fun watchdogOfAnEarlierOperationDoesNothing() {
        val q = GattOpQueue<Op>()
        q.add(cccd6002)
        q.add(write6001)
        val first = q.takeNext()!!
        assertTrue(q.complete { it == cccd6002 })
        q.takeNext()!!
        assertFalse(q.timeOut(first.token))
        assertNull(q.takeNext())
    }

    @Test fun unsolicitedCallbackIsIgnoredWhenIdle() {
        val q = GattOpQueue<Op>()
        assertFalse(q.complete { true })
        assertTrue(q.isIdle)
    }

    @Test fun notStartedFreesTheSlot() {
        val q = GattOpQueue<Op>()
        q.add(write6001)
        q.add(mtu)
        q.notStarted(q.takeNext()!!)
        assertEquals(mtu, q.takeNext()!!.op)
    }

    @Test fun clearForgetsQueueAndInFlight() {
        val q = GattOpQueue<Op>()
        q.add(write6001)
        q.add(mtu)
        val started = q.takeNext()!!
        q.clear()
        assertTrue(q.isIdle)
        assertFalse(q.timeOut(started.token))
        assertNull(q.takeNext())
    }
}
