package com.solarsync.app.ble

import com.solarsync.app.ble.SensorData.*
import org.junit.Assert.*
import org.junit.Test

class ProtocolParserTest {

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun ts(y: Int, m: Int, d: Int, h: Int, min: Int) = LsProtocol.timestamp(y, m, d, h, min)!!

    // 2024-05-17 = 0x07E8, 05, 11
    private val stepEntry = b(
        0xB2, 0x07, 0xE8, 5, 17, 14,
        0x01, 0x2C,       // total 300
        0, 42,            // unk, last run min
        0, 0x00, 0x64,    // unk, run 100
        0, 55,            // unk, last walk min
        0, 0x00, 0xC8     // unk, walk 200
    )

    @Test fun stepHistoryEntryHasNoSubId() {
        val r = LsProtocol.parseGeneral(stepEntry)!!
        assertEquals(listOf(StepHistory(ts(2024, 5, 17, 14, 0), 300, 100, 200)), r)
    }

    @Test fun stepHistoryEndMarker() {
        assertEquals(emptyList<SensorData>(), LsProtocol.parseGeneral(b(0xB2, 0xFD, 0)))
    }

    @Test fun data0AUsesStepEntryFormat() {
        val d = stepEntry.copyOf().also { it[0] = 0x0A.toByte() }
        assertEquals(listOf(StepHistory(ts(2024, 5, 17, 14, 0), 300, 100, 200)), LsProtocol.parseData(d))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseData(b(0x0A, 0xFD, 0)))
    }

    @Test fun b1UsesStepEntryFormat() {
        val d = stepEntry.copyOf().also { it[0] = 0xB1.toByte() }
        assertTrue(LsProtocol.parseData(d)!!.single() is StepHistory)
    }

    @Test fun minuteSteps() {
        val d = b(0x09, 0x07, 0xE8, 5, 17, 14, 33, 12, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals(listOf(StepCount(ts(2024, 5, 17, 14, 33), 12)), LsProtocol.parseData(d))
    }

    @Test fun hrSummary04() {
        val d = b(0x18, 0x04, 0x07, 0xE8, 5, 17, 14, 30, 120, 60, 80)
        assertEquals(listOf(HeartRateSummary(ts(2024, 5, 17, 14, 30), 120, 60, 80)), LsProtocol.parseData(d))
        val f7 = d.copyOf().also { it[0] = 0xF7.toByte() }
        assertEquals(LsProtocol.parseData(d), LsProtocol.parseData(f7))
        val s16 = d.copyOf().also { it[0] = 0x16.toByte() }
        assertEquals(LsProtocol.parseData(d), LsProtocol.parseData(s16))
    }

    @Test fun hrPeriodic03() {
        val d = b(0x18, 0x03, 0x07, 0xE8, 5, 17, 14, 30, 77)
        assertEquals(listOf(HeartRate(77, ts(2024, 5, 17, 14, 30), false)), LsProtocol.parseData(d))
        assertEquals(LsProtocol.parseData(d), LsProtocol.parseData(d.copyOf().also { it[0] = 0xF7.toByte() }))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseData(b(0x18, 0x03, 0x07, 0xE8, 5, 17, 14, 30, 0xFF)))
    }

    @Test fun hrHistoryBlockHasNoSubId() {
        val d = b(0x18, 0x07, 0xE8, 5, 17, 2, 60, 0xFF, 0, 62, 63, 64, 65, 66, 67, 68, 69, 70)
        val r = LsProtocol.parseData(d)!!
        assertEquals(10, r.size) // 0xFF and 0 skipped
        assertEquals(HeartRate(60, ts(2024, 5, 17, 2, 0), false), r[0])
        assertEquals(HeartRate(62, ts(2024, 5, 17, 2, 30), false), r[1])
        assertEquals(HeartRate(70, ts(2024, 5, 17, 3, 50), false), r.last())
    }

    @Test fun hrEndAndEnableEchoes() {
        assertEquals(emptyList<SensorData>(), LsProtocol.parseData(b(0x18, 0xFD, 0)))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseData(b(0x18, 0x01)))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseData(b(0x18, 0x02)))
    }

    @Test fun liveHeartRate() {
        assertEquals(listOf(HeartRate(88, null, true)), LsProtocol.parseData(b(0x16, 0x11, 0, 88)))
        assertEquals(listOf(HeartRate(88, null, true)), LsProtocol.parseGeneral(b(0xE5, 0x11, 0, 88)))
        assertEquals(listOf(HeartRate(91, null, true)), LsProtocol.parseGeneral(b(0xE5, 0x00, 0, 91)))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseGeneral(b(0xE5, 0x11)))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseGeneral(b(0xE5, 0x11, 0, 0xFF)))
    }

    @Test fun pulses() {
        val k = WatchAction.Kind.values()
        assertEquals(listOf(WatchAction(WatchAction.Kind.FIND_PHONE)), LsProtocol.parseGeneral(b(0xD1, 0x0A)))
        assertEquals(listOf(WatchAction(WatchAction.Kind.PLAY_PAUSE)), LsProtocol.parseGeneral(b(0xD1, 0x07)))
        assertEquals(listOf(WatchAction(WatchAction.Kind.NEXT)), LsProtocol.parseData(b(0x12, 0x08)))
        assertEquals(listOf(WatchAction(WatchAction.Kind.PREVIOUS)), LsProtocol.parseData(b(0x12, 0x09)))
        assertEquals(listOf(WatchAction(WatchAction.Kind.HANG_UP)), LsProtocol.parseData(b(0x12, 0x02)))
        assertNull(LsProtocol.parseGeneral(b(0xD1, 0x55)))
        assertEquals(5, k.size)
    }

    @Test fun sport() {
        assertEquals(listOf(SportStart(0x13, "Yoga")), LsProtocol.parseGeneral(b(0xFD, 0x11, 0x13, 0)))
        assertEquals(listOf(SportEnd(0x01, "Jogging")), LsProtocol.parseGeneral(b(0xFD, 0x00, 0x01, 0)))
    }

    @Test fun silentMode() {
        assertEquals(listOf(SilentMode(true)), LsProtocol.parseGeneral(b(0xBE, 0x02, 0x00, 0, 0, 0)))
        assertEquals(listOf(SilentMode(false)), LsProtocol.parseGeneral(b(0xBE, 0x02, 0x08, 0, 0, 0)))
    }

    @Test fun firmwareTrimsNulls() {
        val d = byteArrayOf(0xA1.toByte()) + "RH208DV000924".toByteArray() + byteArrayOf(0, 0, 0)
        assertEquals(listOf(Firmware("RH208DV000924")), LsProtocol.parseGeneral(d))
    }

    @Test fun batteryAndUnknown() {
        assertEquals(listOf(Battery(96)), LsProtocol.parseGeneral(b(0xA2, 96)))
        assertNull(LsProtocol.parseGeneral(b(0x77, 1, 2)))
        assertNull(LsProtocol.parseData(b(0x99, 1)))
        assertEquals(emptyList<SensorData>(), LsProtocol.parseGeneral(b(0x04, 0x07, 0xE8, 5, 17, 1, 2, 3)))
    }

    @Test fun userInfoLayout() {
        val d = LsProtocol.buildUserInfo(175, 68, 5, 10000, true, 31, Gender.MALE)
        assertArrayEquals(
            b(0x05, 0, 175, 0, 68, 5, 0, 0, 0x27, 0x10, 1, 0xA0, 0, 31, 1, 0, 1, 1, 0x28), d
        )
        assertEquals(2, LsProtocol.buildUserInfo(1, 1, 1, 1, false, 1, Gender.FEMALE)[14].toInt())
    }

    @Test fun displayFormat() {
        assertArrayEquals(b(1, 1, 1), LsProtocol.buildDisplayFormat(true, true))
        assertArrayEquals(b(1, 2, 2), LsProtocol.buildDisplayFormat(false, false))
    }

    @Test fun weatherPackets() {
        val w = WeatherForecast(1, -3, 12, -5, listOf(WeatherDay(5, 10, 2), WeatherDay(8, 300, 1), WeatherDay(0x0C, 4, 3)))
        val (today, next) = LsProtocol.buildWeather(w)
        assertArrayEquals(b(0x11, 1, 1, 0, 0, 12, 0), today)
        assertArrayEquals(b(0x11, 2, 5, 0, 10, 2, 8, 0, 255, 1, 0x0C, 0, 4, 3), next)
    }

    @Test fun hrMonitoringCommand() {
        assertArrayEquals(b(0x18, 1), LsProtocol.buildHeartRateMonitoring(true))
        assertArrayEquals(b(0x18, 2), LsProtocol.buildHeartRateMonitoring(false))
    }

    @Test fun alertShort() {
        val p = LsProtocol.buildAlert(0x07, "Hi")
        assertEquals(2, p.size)
        assertArrayEquals(b(0x0F, 0, 0x07, 4, 0, 'H'.code, 0, 'i'.code), p[0])
        assertArrayEquals(b(0x0F, 0xFD), p[1])
    }

    @Test fun alertBatchedAndTruncated() {
        val p = LsProtocol.buildAlert(0x04, "x".repeat(500))
        // 120 chars = 240 bytes: first 44, then 46 per batch -> 44 + 46*5 = 274 >= 240 -> 5 batches total (1 + 4)
        assertEquals(240, p[0][3].toInt() and 0xFF)
        assertTrue(p.all { it.size <= 48 })
        assertEquals(0x0F, p.last()[0].toInt())
        assertEquals(0xFD, p.last()[1].toInt() and 0xFF)
        val body = p.drop(1).dropLast(1)
        body.forEachIndexed { i, pkt -> assertEquals(i + 1, pkt[1].toInt()) }
        val total = (p[0].size - 4) + body.sumOf { it.size - 2 }
        assertEquals(240, total)
    }
}
