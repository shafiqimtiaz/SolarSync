package com.solarsync.app.ble

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertSenderTest {
    private val events = mutableListOf<String>()
    private val sender = AlertSender(timeoutMs = 300, buzzMs = 10) { on -> events += if (on) "buzz" else "stop" }
    private val frames = Ls05Protocol.buildAlert(Ls05NotificationType.GENERIC, "Hello hello!")

    private fun name(frame: ByteArray) = "%02X".format(frame[1])

    @Test fun eachFrameWaitsForTheWatchThenItBuzzes() = runBlocking {
        val sent = sender.send(frames) { frame ->
            events += name(frame)
            launch {
                delay(30)
                events += "ack ${name(frame)}"
                sender.onFrame(frame.copyOf(2))
            }
            true
        }
        assertTrue(sent)
        assertEquals(listOf("00", "ack 00", "01", "ack 01", "FD", "ack FD", "buzz", "stop"), events)
    }

    @Test fun aLostConfirmationDoesNotStopTheAlert() = runBlocking {
        assertTrue(sender.send(frames) { events += name(it); true })
        assertEquals(listOf("00", "01", "FD", "buzz", "stop"), events)
    }

    @Test fun nothingIsSentOrBuzzedWithoutTheWatch() = runBlocking {
        assertFalse(sender.send(frames) { events += name(it); false })
        assertEquals(listOf("00"), events)
    }

    @Test fun twoAlertsDoNotMix() = runBlocking {
        List(2) { async { sender.send(frames) { events += name(it); sender.onFrame(it); true } } }.awaitAll()
        val one = listOf("00", "01", "FD", "buzz", "stop")
        assertEquals(one + one, events)
    }
}
