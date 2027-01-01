package com.solarsync.app.ble

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

/**
 * TDD tests for the Auto Bluetooth Dump capture (1.4.0).
 * Channel-agnostic: packets are logged by service/characteristic UUID, bytes hex,
 * timestamp and the user-level action that triggered them. No protocol command
 * IDs are baked in here; the example bytes below are LS05-1 channel traffic
 * (60ff service, 6001 write / 6002 notify): 0x03 battery, 0x04 time.
 * These tests target the new API before it exists (RED phase).
 */
class BleDebugLogTest {

    // LS05-1 command channel: service 60ff, 6001 write, 6002 notify.
    private val service60ff = UUID.fromString("000060ff-0000-1000-8000-00805f9b34fb")
    private val char6001 = UUID.fromString("00006001-0000-1000-8000-00805f9b34fb")
    private val char6002 = UUID.fromString("00006002-0000-1000-8000-00805f9b34fb")

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun captureStartsOnByDefault() {
        assertTrue(BleDebugLog().isCapturing.value)
    }

    @Test fun txEntryRecordsServiceCharHexAndAction() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x03), action = "sync")
        val e = log.entries.value.single()
        assertEquals(LogEntry.Direction.TX, e.direction)
        assertEquals("60ff", e.serviceUuid)
        assertEquals("6001", e.characteristic)
        assertEquals("03", e.text)
        assertEquals("sync", e.action)
        assertEquals(1, e.byteCount)
        assertTrue(e.timeMs > 0)
    }

    @Test fun txLineIncludesServiceCharActionAndHex() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x04, 0x07, 0xE8, 0x0C, 0x09, 0x0F, 0x3B, 0x00), action = "sync")
        val line = log.entries.value.single().toLine()
        assertTrue(line.contains("TX"))
        assertTrue(line.contains("60ff/6001"))
        assertTrue(line.contains("[sync]"))
        assertTrue(line.contains("04 07 E8 0C 09 0F 3B 00"))
    }

    @Test fun rxInheritsActionOfMostRecentTx() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x03), action = "sync")
        log.rx(service60ff, char6002, b(0x03, 0x64))
        assertEquals("sync", log.entries.value[1].action)
    }

    @Test fun rxWithoutPriorTxHasNoAction() {
        val log = BleDebugLog()
        log.rx(service60ff, char6002, b(0x03, 0x64))
        assertNull(log.entries.value.single().action)
    }

    @Test fun rxEntryCountsAsPacketButInfoDoesNot() {
        val log = BleDebugLog()
        log.tx(char6001, b(0x03))
        log.rx(char6002, b(0x03, 0x64))
        log.info("Connected")
        assertEquals(2, log.packetCount.value)
        assertEquals(3, log.entries.value.size)
    }

    @Test fun entriesStayChronological() {
        val log = BleDebugLog()
        log.tx(char6001, b(0x03))
        log.rx(char6002, b(0x03, 0x64))
        log.tx(char6001, b(0x04))
        assertEquals(listOf("03", "03 64", "04"), log.entries.value.map { it.text })
    }

    @Test fun capacityTrimsOldestEntries() {
        val log = BleDebugLog(capacity = 3)
        log.tx(char6001, b(0x01))
        log.tx(char6001, b(0x02))
        log.tx(char6001, b(0x03))
        log.tx(char6001, b(0x04))
        assertEquals(listOf("02", "03", "04"), log.entries.value.map { it.text })
        assertEquals(3, log.packetCount.value)
    }

    @Test fun payloadByteCapTrimsOldestPackets() {
        val log = BleDebugLog(capacity = 100, maxPayloadBytes = 10)
        log.tx(char6001, b(0x01, 0x02, 0x03, 0x04)) // 4 bytes
        log.tx(char6001, b(0x05, 0x06, 0x07, 0x08)) // 4 bytes
        log.tx(char6001, b(0x09, 0x0A, 0x0B, 0x0C)) // 4 bytes -> total 12 > 10, oldest must go
        assertEquals(listOf("05 06 07 08", "09 0A 0B 0C"), log.entries.value.map { it.text })
        assertEquals(2, log.packetCount.value)
    }

    @Test fun payloadByteCapKeepsInfoEntries() {
        val log = BleDebugLog(capacity = 100, maxPayloadBytes = 4)
        log.info("Connected")
        log.tx(char6001, b(0x01, 0x02, 0x03, 0x04))
        log.tx(char6001, b(0x05, 0x06, 0x07, 0x08))
        assertTrue(log.entries.value.any { it.direction == LogEntry.Direction.INFO })
    }

    @Test fun captureOffDropsTxAndRxButKeepsInfo() {
        val log = BleDebugLog()
        log.stopCapture()
        assertFalse(log.isCapturing.value)
        log.tx(char6001, b(0x03))
        log.rx(char6002, b(0x03, 0x64))
        log.info("still logged")
        assertEquals(0, log.packetCount.value)
        assertTrue(log.entries.value.any { it.text == "still logged" })
        log.startCapture()
        assertTrue(log.isCapturing.value)
        log.tx(char6001, b(0x03))
        assertEquals(1, log.packetCount.value)
    }

    @Test fun clearResetsEntriesAndPacketCount() {
        val log = BleDebugLog()
        log.tx(char6001, b(0x01))
        log.rx(char6002, b(0x02))
        log.clear()
        assertTrue(log.entries.value.isEmpty())
        assertEquals(0, log.packetCount.value)
    }

    @Test fun exportFileNameHasTimestampedLogSuffix() {
        val name = bluetoothDumpFileName(1796250000000L)
        assertTrue(name.startsWith("solarsync-bt-dump-"))
        assertTrue(name.endsWith(".log"))
        assertTrue(Regex("solarsync-bt-dump-\\d{8}-\\d{6}\\.log").matches(name))
        assertEquals(name, bluetoothDumpFileName(1796250000000L))
    }

    @Test fun theClipboardKeepsTheNewestLinesThatFit() {
        assertEquals("bb\ncc", newestLines(listOf("aaaa", "bb", "cc"), 8))
        assertEquals("aaaa\nbb\ncc", newestLines(listOf("aaaa", "bb", "cc"), 11))
        assertEquals("", newestLines(emptyList(), 8))
    }

    @Test fun exportTextRendersEntriesInOrder() {
        val log = BleDebugLog()
        log.tx(char6001, b(0x03))
        log.rx(char6002, b(0x03, 0x64))
        val text = log.exportText()
        val lines = text.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("TX"))
        assertTrue(lines[1].contains("RX"))
    }

    @Test fun toSpacedHexFormatsBytes() {
        assertEquals("", ByteArray(0).toSpacedHex())
        assertEquals("0A", b(0x0A).toSpacedHex())
        assertEquals("01 1A FF", b(0x01, 0x1A, 0xFF).toSpacedHex())
    }

    @Test fun txLineOnCommandChannelIsLabelledWithOpcodeName() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x03), action = "sync")
        val line = log.entries.value.single().toLine()
        assertTrue(line.contains("// battery"))
    }

    @Test fun rxLineOnCommandChannelIsLabelledWithOpcodeName() {
        val log = BleDebugLog()
        log.rx(service60ff, char6002, b(0x09, 0x07, 0xEA))
        assertTrue(log.entries.value.single().toLine().contains("// live steps"))
    }

    @Test fun unknownOpcodeOnCommandChannelIsLabelledUnknown() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x99, 0x01))
        assertTrue(log.entries.value.single().toLine().contains("// UNKNOWN opcode"))
    }

    @Test fun undecodedHistoryOpcodeIsLabelledUndecoded() {
        val log = BleDebugLog()
        log.rx(service60ff, char6002, b(0x1E, 0x01, 0x02, 0x03, 0x04, 0x05))
        assertTrue(log.entries.value.single().toLine().contains("// sleep record (undecoded)"))
    }

    @Test fun nonCommandChannelIsNotLabelled() {
        val log = BleDebugLog()
        val service55ff = UUID.fromString("000055ff-0000-1000-8000-00805f9b34fb")
        val char33f1 = UUID.fromString("000033f1-0000-1000-8000-00805f9b34fb")
        log.tx(service55ff, char33f1, b(0x03))
        assertFalse(log.entries.value.single().toLine().contains("//"))
    }

    @Test fun infoLineIsNotLabelled() {
        val log = BleDebugLog()
        log.info("Connected")
        assertFalse(log.entries.value.single().toLine().contains("//"))
    }

    @Test fun exportTextIncludesOpcodeLabels() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x03))
        log.rx(service60ff, char6002, b(0x03, 0x64))
        val text = log.exportText()
        assertTrue(text.contains("// battery"))
    }

    @Test fun parseHexRoundTripsSpacedHex() {
        val bytes = b(0x01, 0x1A, 0xFF)
        assertArrayEquals(bytes, parseHex(bytes.toSpacedHex()))
        assertArrayEquals(bytes, parseHex("0x01,0x1A,0xFF"))
        assertNull(parseHex("ZZ"))
        assertNull(parseHex(""))
        assertNull(parseHex("0A1"))
    }

    @Test fun notificationTextIsNotLogged() {
        val log = BleDebugLog()
        // "Hi" as UTF-16BE in a first frame: 0F 00 <type> <len> 00 48 00 69
        log.tx(service60ff, char6001, b(0x0F, 0x00, 0x04, 0x04, 0x00, 0x48, 0x00, 0x69), action = BleDebugLog.ACTION_NOTIFICATION)
        log.tx(service60ff, char6001, b(0x0F, 0x01, 0x00, 0x21), action = BleDebugLog.ACTION_NOTIFICATION)
        log.tx(service60ff, char6001, b(0x0F, 0xFD), action = BleDebugLog.ACTION_NOTIFICATION)
        assertEquals(
            listOf("0F 00 04 04 <4 bytes of text hidden>", "0F 01 <2 bytes of text hidden>", "0F FD"),
            log.entries.value.map { it.text }
        )
        assertFalse(log.exportText().contains("00 48 00 69"))
        assertEquals(8, log.entries.value.first().byteCount)
    }

    @Test fun otherTrafficIsLoggedInFull() {
        val log = BleDebugLog()
        log.tx(service60ff, char6001, b(0x0F, 0x00, 0x04, 0x02, 0x00, 0x48), action = "manual send")
        assertEquals("0F 00 04 02 00 48", log.entries.value.single().text)
    }
}
