package com.solarsync.app.ui.screens

import com.solarsync.app.ble.AckState
import com.solarsync.app.ble.WatchSetting
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchSyncSummaryTest {
    @Test fun disconnected() =
        assertEquals(WatchSyncSummary("Connect to send", SyncTone.QUIET), watchSyncSummary(false, mapOf(WatchSetting.DND to AckState.NO_REPLY)))

    @Test fun nothingSentYet() =
        assertEquals(WatchSyncSummary("Waiting for watch", SyncTone.QUIET), watchSyncSummary(true, emptyMap()))

    @Test fun sendingWins() = assertEquals(
        SyncTone.QUIET,
        watchSyncSummary(true, mapOf(WatchSetting.DND to AckState.NO_REPLY, WatchSetting.PROFILE to AckState.SENDING)).tone
    )

    @Test fun countsUnconfirmed() = assertEquals(
        WatchSyncSummary("2 not confirmed", SyncTone.WARN),
        watchSyncSummary(
            true,
            mapOf(WatchSetting.DND to AckState.NO_REPLY, WatchSetting.SEDENTARY to AckState.NO_REPLY, WatchSetting.PROFILE to AckState.CONFIRMED)
        )
    )

    @Test fun allConfirmed() = assertEquals(
        WatchSyncSummary("✓ Set on watch", SyncTone.OK),
        watchSyncSummary(true, mapOf(WatchSetting.DND to AckState.CONFIRMED, WatchSetting.PROFILE to AckState.CONFIRMED))
    )
}
