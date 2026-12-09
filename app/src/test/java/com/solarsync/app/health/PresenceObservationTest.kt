package com.solarsync.app.health

import android.os.Build
import com.solarsync.app.ble.Ls05Protocol
import org.junit.Assert.*
import org.junit.Test

/**
 * TDD tests for Phase 1: presence-observation strategy, Android 16 removeBond gating,
 * and LS05-1 opcode labels for the Bluetooth log. All pure Kotlin (no Android runtime).
 */
class PresenceObservationTest {

    // ---- decidePresenceStrategy ----

    @Test fun companionWinsWhenAssociatedOnApi31() {
        assertEquals(
            PresenceStrategy.COMPANION,
            decidePresenceStrategy(Build.VERSION_CODES.S, companionAvailable = true, associated = true, hasScanPermission = true)
        )
    }

    @Test fun scanFallbackWhenNotAssociated() {
        assertEquals(
            PresenceStrategy.PENDING_INTENT_SCAN,
            decidePresenceStrategy(Build.VERSION_CODES.S, companionAvailable = true, associated = false, hasScanPermission = true)
        )
    }

    @Test fun scanFallbackWhenCompanionUnavailable() {
        assertEquals(
            PresenceStrategy.PENDING_INTENT_SCAN,
            decidePresenceStrategy(Build.VERSION_CODES.TIRAMISU, companionAvailable = false, associated = false, hasScanPermission = true)
        )
    }

    @Test fun scanFallbackOnApi26WithoutCompanion() {
        assertEquals(
            PresenceStrategy.PENDING_INTENT_SCAN,
            decidePresenceStrategy(Build.VERSION_CODES.O, companionAvailable = false, associated = false, hasScanPermission = true)
        )
    }

    @Test fun noneWhenNoScanPermissionAndNoCompanion() {
        assertEquals(
            PresenceStrategy.NONE,
            decidePresenceStrategy(Build.VERSION_CODES.TIRAMISU, companionAvailable = false, associated = false, hasScanPermission = false)
        )
    }

    @Test fun noneBelowApi26() {
        assertEquals(
            PresenceStrategy.NONE,
            decidePresenceStrategy(Build.VERSION_CODES.N_MR1, companionAvailable = false, associated = false, hasScanPermission = false)
        )
    }

    @Test fun companionNeedsApi31EvenWhenAssociated() {
        assertEquals(
            PresenceStrategy.PENDING_INTENT_SCAN,
            decidePresenceStrategy(Build.VERSION_CODES.R, companionAvailable = true, associated = true, hasScanPermission = true)
        )
    }

    // ---- removeBond gating (Android 16 = API 36) ----

    @Test fun removeBondUnavailableBelowAndroid16() {
        assertFalse(isRemoveBondAvailable(35))
        assertFalse(isRemoveBondAvailable(33))
    }

    @Test fun removeBondAvailableOnAndroid16() {
        assertTrue(isRemoveBondAvailable(36))
        assertTrue(isRemoveBondAvailable(37))
        assertEquals(36, ANDROID_16_API_LEVEL)
    }

    // ---- LS05-1 opcode labels for the Bluetooth log ----

    @Test fun opcodeNamesCoverVerifiedCommands() {
        assertEquals("battery", Ls05Protocol.opcodeName(0x03))
        assertEquals("version", Ls05Protocol.opcodeName(0x02))
        assertEquals("time", Ls05Protocol.opcodeName(0x04))
        assertEquals("live steps", Ls05Protocol.opcodeName(0x09))
        assertEquals("live heart rate", Ls05Protocol.opcodeName(0x16))
        assertEquals("notification", Ls05Protocol.opcodeName(0x0F))
        assertEquals("weather", Ls05Protocol.opcodeName(0x11))
        assertEquals("alarm", Ls05Protocol.opcodeName(0x06))
        assertEquals("watch face", Ls05Protocol.opcodeName(0x1A))
        assertEquals("bind", Ls05Protocol.opcodeName(0x20))
    }

    @Test fun opcodeNamesMarkUndecodedHistory() {
        assertEquals("step history (undecoded)", Ls05Protocol.opcodeName(0x0A))
        assertEquals("sleep header (undecoded)", Ls05Protocol.opcodeName(0x1D))
        assertEquals("sleep record (undecoded)", Ls05Protocol.opcodeName(0x1E))
    }

    @Test fun opcodeNamesFlagDangerousCommands() {
        assertTrue(Ls05Protocol.opcodeName(0x07).contains("DANGEROUS"))
        assertTrue(Ls05Protocol.opcodeName(0x17).contains("DANGEROUS"))
    }

    @Test fun unknownOpcodeIsLabelledUnknown() {
        assertEquals("UNKNOWN opcode", Ls05Protocol.opcodeName(0x99))
        assertEquals("UNKNOWN opcode", Ls05Protocol.opcodeName(0x00))
    }
}
