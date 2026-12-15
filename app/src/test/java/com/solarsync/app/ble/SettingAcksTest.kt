package com.solarsync.app.ble

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SettingAcksTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val acks = SettingAcks(scope, timeoutMs = 150)

    @After fun tearDown() = scope.cancel()

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    private fun awaitState(setting: WatchSetting, want: AckState) = runBlocking {
        withTimeout(2_000) { acks.state.first { it[setting] == want } }
    }

    @Test fun echoesMapToSettings() {
        assertEquals(WatchSetting.PROFILE, ackedSetting(b(0x05)))
        assertEquals(WatchSetting.DISPLAY, ackedSetting(b(0x01, 0x01, 0x01)))
        assertEquals(WatchSetting.HEART_RATE, ackedSetting(b(0x18, 0x01)))
        assertEquals(WatchSetting.HEART_RATE, ackedSetting(b(0x18, 0x02)))
        assertEquals(WatchSetting.SEDENTARY, ackedSetting(b(0x14, 0x01)))
        assertEquals(WatchSetting.DND, ackedSetting(b(0x15, 0x00)))
    }

    @Test fun heartRateReadingsAreNotAnEcho() {
        assertNull(ackedSetting(b(0x18, 0x03, 0x07, 0xEA, 0x0C, 0x0F, 0x0A, 0x01, 0x48)))
        assertNull(ackedSetting(b(0x18, 0x04)))
        assertNull(ackedSetting(b(0x18)))
        assertNull(ackedSetting(b(0x06, 0x01)))
        assertNull(ackedSetting(ByteArray(0)))
    }

    @Test fun echoConfirmsAfterOneWrite() {
        val writes = AtomicInteger()
        acks.send(WatchSetting.DND) {
            writes.incrementAndGet()
            acks.onFrame(b(0x15, 0x00))
        }
        awaitState(WatchSetting.DND, AckState.CONFIRMED)
        assertEquals(1, writes.get())
    }

    @Test fun silenceRetriesOnceThenGivesUp() {
        val writes = AtomicInteger()
        acks.send(WatchSetting.SEDENTARY) { writes.incrementAndGet() }
        assertEquals(AckState.SENDING, acks.state.value[WatchSetting.SEDENTARY])
        awaitState(WatchSetting.SEDENTARY, AckState.NO_REPLY)
        assertEquals(2, writes.get())
    }

    @Test fun echoOnTheRetryConfirms() {
        val writes = AtomicInteger()
        acks.send(WatchSetting.PROFILE) { if (writes.incrementAndGet() == 2) acks.onFrame(b(0x05, 0x01)) }
        awaitState(WatchSetting.PROFILE, AckState.CONFIRMED)
        assertEquals(2, writes.get())
    }

    @Test fun anotherSettingsEchoDoesNotConfirm() {
        acks.send(WatchSetting.DISPLAY) { acks.onFrame(b(0x14, 0x01)) }
        awaitState(WatchSetting.DISPLAY, AckState.NO_REPLY)
    }

    @Test fun resetForgetsEverything() = runBlocking {
        acks.send(WatchSetting.HEART_RATE) { }
        acks.reset()
        assertEquals(emptyMap<WatchSetting, AckState>(), acks.state.value)
        delay(400)
        assertEquals(emptyMap<WatchSetting, AckState>(), acks.state.value)
    }
}
