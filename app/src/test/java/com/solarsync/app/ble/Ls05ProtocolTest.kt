package com.solarsync.app.ble

import com.solarsync.app.ble.SensorData.*
import org.junit.Assert.*
import org.junit.Test

/**
 * LS05-1 protocol tests (eralpozcan/haylou-ls05 PROTOCOL.md vectors).
 * These test the LS05-1 codec only; LS02 behaviour lives in ProtocolParserTest.
 */
class Ls05ProtocolTest {

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun ts(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) = LsProtocol.timestamp(y, m, d, h, min)!!

    // ---- Model identification ----

    @Test fun identifyByAdvertisedName() {
        assertEquals(WatchModel.LS05_1, identifyWatchModel("Haylou Solar", null))
        assertEquals(WatchModel.LS02, identifyWatchModel("Haylou Smart Watch 2", null))
        assertEquals(WatchModel.UNKNOWN, identifyWatchModel(null, null))
        assertEquals(WatchModel.UNKNOWN, identifyWatchModel("Some Other Watch", null))
    }

    @Test fun identifyByFirmware() {
        assertEquals(WatchModel.LS05_1, identifyWatchModel(null, "RH192IBV003006"))
        assertEquals(WatchModel.LS02, identifyWatchModel(null, "RH208DV000924"))
        // Name wins over a conflicting firmware string.
        assertEquals(WatchModel.LS05_1, identifyWatchModel("Haylou Solar", "RH208DV000924"))
    }

    // ---- Bind (0x20) ----

    @Test fun bindRequestIsUserIdBigEndian() {
        assertArrayEquals(b(0x20, 0x02, 0x01, 0x02, 0x03, 0x04), Ls05Protocol.buildBind(0x01020304))
    }

    @Test fun bindReplyCodes() {
        assertEquals(BindCode.ALREADY_BOUND, Ls05Protocol.parseBindReply(b(0x20, 0x04, 1)))
        assertEquals(BindCode.CONFIRMED, Ls05Protocol.parseBindReply(b(0x20, 0x04, 2)))
        assertEquals(BindCode.WAIT, Ls05Protocol.parseBindReply(b(0x20, 0x04, 3)))
        assertEquals(BindCode.PROMPT_SHOWN, Ls05Protocol.parseBindReply(b(0x20, 0x04, 4)))
        assertEquals(BindCode.CANCELLED, Ls05Protocol.parseBindReply(b(0x20, 0x04, 5)))
        assertEquals(BindCode.UNKNOWN, Ls05Protocol.parseBindReply(b(0x20, 0x04, 9)))
        assertNull(Ls05Protocol.parseBindReply(b(0x20, 0x02, 1)))
        assertNull(Ls05Protocol.parseBindReply(b(0x20, 0x04)))
        assertEquals(
            listOf(BindReply(BindCode.CONFIRMED)),
            Ls05Protocol.parse6002(b(0x20, 0x04, 2))
        )
    }

    // ---- Version / battery / time ----

    @Test fun versionRequestAndReply() {
        assertArrayEquals(b(0x02), Ls05Protocol.buildVersionRequest())
        val d = byteArrayOf(0x02) + "RH192IBV003006".toByteArray() + byteArrayOf(0, 0)
        assertEquals(listOf(Firmware("RH192IBV003006")), Ls05Protocol.parse6002(d))
        assertNull(Ls05Protocol.parse6002(b(0x02)))
    }

    @Test fun batteryRequestAndReply() {
        assertArrayEquals(b(0x03), Ls05Protocol.buildBatteryRequest())
        assertEquals(listOf(Battery(95)), Ls05Protocol.parse6002(b(0x03, 95)))
        assertNull(Ls05Protocol.parse6002(b(0x03)))
    }

    @Test fun timeFrameHasTrailingZero() {
        // LS05-1: 04 YY YY MM DD hh mm ss 00 (9 bytes). LS02 has no trailing byte.
        assertArrayEquals(
            b(0x04, 0x07, 0xEA, 12, 9, 14, 30, 5, 0x00),
            Ls05Protocol.buildTime(2026, 12, 9, 14, 30, 5)
        )
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x04, 0x07, 0xEA, 12, 9, 14, 30, 5, 0)))
    }

    @Test
    fun `time frame trailing byte is the signed UTC offset in hours`() {
        assertArrayEquals(
            b(0x04, 0x07, 0xEA, 12, 9, 14, 30, 5, 0xFB),
            Ls05Protocol.buildTime(2026, 12, 9, 14, 30, 5, utcOffsetHours = -5)
        )
        assertArrayEquals(
            b(0x04, 0x07, 0xEA, 12, 9, 14, 30, 5, 0x03),
            Ls05Protocol.buildTime(2026, 12, 9, 14, 30, 5, utcOffsetHours = 3)
        )
    }

    @Test fun displayFormat() {
        assertArrayEquals(b(0x01, 0x01, 0x01), Ls05Protocol.buildDisplayFormat(metric = true, is24h = true))
        assertArrayEquals(b(0x01, 0x02, 0x02), Ls05Protocol.buildDisplayFormat(metric = false, is24h = false))
    }

    @Test fun heartRateAuto() {
        assertArrayEquals(b(0x18, 0x01), Ls05Protocol.buildHeartRateAuto(true))
        assertArrayEquals(b(0x18, 0x02), Ls05Protocol.buildHeartRateAuto(false))
    }

    @Test fun heartRateAutoAckParsesAsEmpty() {
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x18, 0x01)))
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x18, 0x02, 0x00)))
    }

    @Test fun userProfile() {
        assertArrayEquals(
            b(0x05, 0x00, 175, 0x00, 70, 10, 0x00, 0x00, 0x27, 0x10, 1, 255, 0, 30, 1, 0, 2, 1, 0),
            Ls05Protocol.buildUserProfile(175, 70, 10, 10_000, true, 30, male = true, languageId = 2, metric = true)
        )
    }

    @Test fun userProfileCoercesRanges() {
        val p = Ls05Protocol.buildUserProfile(175, 70, 0, 20_000, false, 30, male = false, languageId = 5, metric = false, hrHigh = 180, hrLow = 40, lostWarning = true)
        assertEquals(19, p.size)
        assertEquals(1, p[5].toInt())
        assertEquals(0, p[10].toInt())
        assertEquals(180, p[11].toInt() and 0xFF)
        assertEquals(1, p[15].toInt())
        assertEquals(5, p[16].toInt())
        assertEquals(2, p[17].toInt())
        assertEquals(40, p[18].toInt())
        assertEquals(255, Ls05Protocol.buildUserProfile(175, 70, 999, 1, true, 30, true, 2, true)[5].toInt() and 0xFF)
    }

    @Test fun watchFaceFileMagic() {
        assertEquals(true, Ls05Protocol.isWatchFaceFile("HSWT".toByteArray() + byteArrayOf(1, 2)))
        assertEquals(false, Ls05Protocol.isWatchFaceFile("PK\u0003\u0004".toByteArray()))
        assertEquals(false, Ls05Protocol.isWatchFaceFile("HSW".toByteArray()))
    }

    @Test fun languageFromPhoneLocale() {
        assertEquals(Ls05Language.GERMAN, Ls05Protocol.languageIdFor("de"))
        assertEquals(Ls05Language.ENGLISH, Ls05Protocol.languageIdFor("xx"))
    }

    // ---- Live steps (0x09) ----

    @Test fun liveStepsRequest() {
        assertArrayEquals(b(0x09), Ls05Protocol.buildLiveStepsRequest())
    }

    @Test fun liveStepsReportSampleFrame() {
        // PROTOCOL.md sample: 09 07 ea 0a 0a 02 00 28 00 00 00 00 00 29 2a 00 00 28
        // walk u16 BE [16..17] = 40, run u16 BE [11..12] = 0, total = 40, matching the
        // sample's "(40 steps)" annotation. Bytes [13]/[14] (41/42) are undecoded.
        val d = b(0x09, 0x07, 0xEA, 0x0A, 0x0A, 0x02, 0x00, 0x28, 0, 0, 0, 0, 0, 0x29, 0x2A, 0, 0, 0x28)
        assertEquals(listOf(LiveSteps(ts(2026, 10, 10), 40, 0, 40)), Ls05Protocol.parse6002(d))
        // Walk + run split: walk 200 at [16..17], run 100 at [11..12].
        val split = b(0x09, 0x07, 0xEA, 0x0A, 0x0A, 0x02, 0, 0, 0, 0, 0, 0, 0x64, 0, 0, 0, 0x00, 0xC8)
        assertEquals(listOf(LiveSteps(ts(2026, 10, 10), 200, 100, 300)), Ls05Protocol.parse6002(split))
    }

    @Test fun liveStepsShortFrameIsNull() {
        assertNull(Ls05Protocol.parse6002(b(0x09, 0x07, 0xEA, 0x0A)))
    }

    // ---- Live heart rate (0x16) ----

    @Test fun liveHeartRate() {
        assertArrayEquals(b(0x16), Ls05Protocol.buildLiveHeartRateRequest())
        assertEquals(listOf(HeartRate(72, null, true)), Ls05Protocol.parse6002(b(0x16, 0x11, 0, 72)))
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x16, 0x11)))
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x16, 0x11, 0, 0xFF)))
        assertNull(Ls05Protocol.parse6002(b(0x16, 0x00, 0, 72)))
    }

    // ---- HR summary / per-minute pushes (0x18) ----

    @Test fun hrSummaryPush() {
        val d = b(0x18, 0x04, 0x07, 0xE8, 5, 17, 14, 30, 120, 60, 80)
        assertEquals(listOf(HeartRateSummary(ts(2024, 5, 17, 14, 30), 120, 60, 80)), Ls05Protocol.parse6002(d))
    }

    @Test fun hrPerMinutePush() {
        val d = b(0x18, 0x03, 0x07, 0xE8, 5, 17, 14, 30, 77)
        assertEquals(listOf(HeartRate(77, ts(2024, 5, 17, 14, 30), false)), Ls05Protocol.parse6002(d))
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x18, 0x03, 0x07, 0xE8, 5, 17, 14, 30, 0xFF)))
    }

    @Test fun hrHistoryBlockIsNotParsedOnLs05() {
        // The LS02 12-sample 2-hour block (second byte >= 0x07) must NOT be decoded on
        // LS05-1: no history pull is published for this watch.
        val d = b(0x18, 0x07, 0xE8, 5, 17, 2, 60, 0xFF, 0, 62, 63, 64, 65, 66, 67, 68, 69, 70)
        assertNull(Ls05Protocol.parse6002(d))
    }

    // ---- Step history (0x0A) / sleep (0x1D/0x1E) ----

    @Test fun stepHistoryRequest() {
        assertArrayEquals(
            b(0x0A, 0x07, 0xEA, 12, 9, 0, 0),
            Ls05Protocol.buildStepHistoryRequest(2026, 12, 9)
        )
    }

    @Test fun stepHistoryHourIsDecoded() {
        val d = b(0x0A, 0x07, 0xEA, 12, 9, 14, 0x01, 0x2C, 0x0E, 0x10, 0, 0x00, 0x64, 0x00, 0x30, 0, 0x00, 0xC8)
        val h = Ls05Protocol.parse6002(d)!!.single() as StepHistory
        assertEquals(LsProtocol.timestamp(2026, 12, 9, 14, 0), h.hourTimestamp)
        assertEquals(300, h.totalSteps)
        assertEquals(100, h.runSteps)
        assertEquals(200, h.walkSteps)
    }

    @Test fun stepHistoryFrameWhoseTotalIsNotRunPlusWalkStaysRaw() {
        val d = b(0x0A, 0x07, 0xEA, 12, 9, 14, 0x01, 0x2D, 0x0E, 0x10, 0, 0x00, 0x64, 0x00, 0x30, 0, 0x00, 0xC8)
        assertTrue(Ls05Protocol.parse6002(d)!!.single() is UndecodedHistory)
        assertTrue(Ls05Protocol.parse6002(b(0x0A, 0x07, 0xEA, 12, 9, 24, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))!!.single() is UndecodedHistory)
    }

    @Test fun stepHistoryFramesAreUndecoded() {
        val d = b(0x0A, 0x07, 0xEA, 12, 9, 1, 2, 3, 4, 5)
        val r = Ls05Protocol.parse6002(d)!!
        assertEquals(1, r.size)
        val u = r.single() as UndecodedHistory
        assertEquals(UndecodedHistory.Kind.STEP_HISTORY, u.kind)
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x0A, 0xFD, 0)))
    }

    @Test fun sleepFramesAreUndecoded() {
        val header = Ls05Protocol.parse6002(b(0x1D, 1, 2, 3))!!.single() as UndecodedHistory
        assertEquals(UndecodedHistory.Kind.SLEEP_HEADER, header.kind)
        val record = Ls05Protocol.parse6002(b(0x1E, 1, 2, 3, 4, 5, 6))!!.single() as UndecodedHistory
        assertEquals(UndecodedHistory.Kind.SLEEP_RECORD, record.kind)
    }

    @Test fun sleepHistoryRequestIsGuessedFrame() {
        assertArrayEquals(b(0x1D, 0x01), Ls05Protocol.buildSleepHistoryRequest())
    }

    // ---- Notifications (0x0F) ----

    @Test fun notifyShort() {
        val p = Ls05Protocol.buildAlert(Ls05NotificationType.WHATSAPP, "Hi")
        assertEquals(2, p.size)
        assertArrayEquals(b(0x0F, 0, 15, 4, 0, 'H'.code, 0, 'i'.code), p[0])
        assertArrayEquals(b(0x0F, 0xFD), p[1])
        assertTrue(p.all { it.size <= Ls05Protocol.maxPayloadBytes(23) })
    }

    @Test fun notifyChunkingFirst16Then18() {
        // 60 chars = 120 bytes UTF-16BE: first 16, then 18 x 5 = 90, then 14 -> 7 frames + end.
        val p = Ls05Protocol.buildAlert(Ls05NotificationType.GENERIC, "x".repeat(60))
        assertEquals(8, p.size)
        assertEquals(4 + 16, p[0].size)
        assertEquals(120, p[0][3].toInt() and 0xFF)
        assertEquals(2 + 18, p[1].size)
        assertEquals(2 + 14, p[6].size)
        assertArrayEquals(b(0x0F, 0xFD), p[7])
        (1..6).forEach { i -> assertEquals(i, p[i][1].toInt()) }
        val total = (p[0].size - 4) + p.subList(1, 7).sumOf { it.size - 2 }
        assertEquals(120, total)
    }

    @Test fun notifyTruncatedToWhatTheWatchKeeps() {
        val p = Ls05Protocol.buildAlert(Ls05NotificationType.GENERIC, "x".repeat(200))
        assertEquals(160, p[0][3].toInt() and 0xFF)
        val emojiAtTheCut = Ls05Protocol.buildAlert(Ls05NotificationType.GENERIC, "x".repeat(79) + "\uD83D\uDE00")
        assertEquals(158, emojiAtTheCut[0][3].toInt() and 0xFF)
        assertTrue(p.all { it.size <= 20 })
    }

    @Test fun notificationTypeMapping() {
        assertEquals(1, Ls05Protocol.notificationTypeFor("com.android.dialer", true))
        assertEquals(15, Ls05Protocol.notificationTypeFor("com.whatsapp", false))
        assertEquals(19, Ls05Protocol.notificationTypeFor("com.facebook.orca", false))
        assertEquals(10, Ls05Protocol.notificationTypeFor("com.facebook.katana", false))
        assertEquals(13, Ls05Protocol.notificationTypeFor("com.instagram.android", false))
        assertEquals(11, Ls05Protocol.notificationTypeFor("com.twitter.android", false))
        assertEquals(18, Ls05Protocol.notificationTypeFor("com.skype.raider", false))
        assertEquals(16, Ls05Protocol.notificationTypeFor("jp.naver.line.android", false))
        assertEquals(20, Ls05Protocol.notificationTypeFor("com.viber.voip", false))
        assertEquals(5, Ls05Protocol.notificationTypeFor("com.tencent.mm", false))
        assertEquals(4, Ls05Protocol.notificationTypeFor("com.google.android.apps.messaging", false))
        assertEquals(4, Ls05Protocol.notificationTypeFor("com.samsung.android.messaging", false))
        assertEquals(4, Ls05Protocol.notificationTypeFor("com.example.unknown", false))
    }

    @Test fun ls02AlertTranslation() {
        assertEquals(0x07, Ls05Protocol.toLs02AlertType(15)) // WhatsApp LS05 15 -> LS02 0x07
        assertEquals(0x09, Ls05Protocol.toLs02AlertType(19))
        assertEquals(0x00, Ls05Protocol.toLs02AlertType(1))
        assertEquals(0x04, Ls05Protocol.toLs02AlertType(21)) // VK has no LS02 type -> generic
    }

    // ---- Weather (0x11, 7-day) ----

    @Test fun weatherSignMagnitudeTemps() {
        assertEquals(0x05, Ls05Protocol.encodeTemp(5).toInt())
        assertEquals(0x85, Ls05Protocol.encodeTemp(-5).toInt() and 0xFF)
        assertEquals(0x00, Ls05Protocol.encodeTemp(0).toInt())
        assertEquals(0xFF, Ls05Protocol.encodeTemp(-200).toInt() and 0xFF) // magnitude capped at 127
    }

    @Test fun weatherSevenDayFrames() {
        val w = WeatherForecast7Day(
            type = 1, currentTemp = 20, maxTemp = 25, minTemp = 10,
            pm25 = 12, airQuality = 50, city = "Toronto",
            nextDays = listOf(
                WeatherDay7(2, 22, 11), WeatherDay7(7, -3, -5), WeatherDay7(5, 30, 20),
                WeatherDay7(6, 0, -1), WeatherDay7(3, 18, 9), WeatherDay7(8, 12, 4)
            )
        )
        val (f1, f2, f3) = Ls05Protocol.buildWeather7Day(w)
        // Frame 1: 11 01 <code u16 LE> cur high low pm25 BE air BE city(8B, "Toro" UTF-16BE)
        assertArrayEquals(
            b(0x11, 0x01, 0x01, 0x00, 20, 25, 10, 0, 12, 0, 50,
                0, 0x54, 0, 0x6F, 0, 0x72, 0, 0x6F),
            f1
        )
        // Frame 2: days 2-5, frame 3: days 6-7. Negative temps are sign-magnitude.
        assertArrayEquals(b(0x11, 0x02, 2, 22, 11, 7, 0x83, 0x85, 5, 30, 20, 6, 0, 0x81), f2)
        assertArrayEquals(b(0x11, 0x03, 3, 18, 9, 8, 12, 4), f3)
        assertTrue(listOf(f1, f2, f3).all { it.size <= 20 })
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x11, 0x01)))
    }

    @Test fun wmoToLs05WeatherType() {
        assertEquals(1, Ls05Protocol.ls05WeatherType(0))
        assertEquals(2, Ls05Protocol.ls05WeatherType(2))
        assertEquals(3, Ls05Protocol.ls05WeatherType(3))
        assertEquals(4, Ls05Protocol.ls05WeatherType(80))
        assertEquals(5, Ls05Protocol.ls05WeatherType(95))
        assertEquals(6, Ls05Protocol.ls05WeatherType(71)) // snow sent as sleet
        assertEquals(7, Ls05Protocol.ls05WeatherType(63))
        assertEquals(8, Ls05Protocol.ls05WeatherType(65))
        assertEquals(0, Ls05Protocol.ls05WeatherType(999))
    }

    // ---- Alarm (0x06) ----

    @Test fun alarmSetAndDisable() {
        assertArrayEquals(
            b(0x06, 0x7F, 7, 30, 0x02, 0x08, 0x06, 0x00, 0x02),
            Ls05Protocol.buildAlarmSet(slot = 2, repeatMask = 0x7F, hour = 7, minute = 30)
        )
        assertArrayEquals(
            b(0x06, 0x60, 0, 0, 0, 0, 0, 0, 0x03),
            Ls05Protocol.buildAlarmDisable(slot = 3)
        )
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x06, 0x01)))
    }

    // ---- Watch face (0x1A, query only) ----

    @Test fun watchFaceQueryAndReply() {
        assertArrayEquals(b(0x1A, 0x01), Ls05Protocol.buildWatchFaceQuery())
        val d = b(0x1A, 0x01, 0, 0, 0, 1, 0, 0xF0, 0, 0xF0, 0x02, 0, 0x10, 0, 0)
        assertEquals(
            listOf(WatchFaceInfo(plateId = 1, width = 240, height = 240, type = 2, maxSizeBytes = 1_048_576)),
            Ls05Protocol.parse6002(d)
        )
        assertNull(Ls05Protocol.parse6002(b(0x1A, 0x01, 0, 0)))
    }

    // ---- Language (0x25) / music keys (0x12) / subscribe hello (0x1C) ----

    @Test fun languageEcho() {
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x25, 0xAB, 0x02)))
    }

    @Test fun musicKeys() {
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.PLAY_PAUSE)),
            Ls05Protocol.parse6002(b(0x12, 0x07))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.NEXT)),
            Ls05Protocol.parse6002(b(0x12, 0x08))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.PREVIOUS)),
            Ls05Protocol.parse6002(b(0x12, 0x09))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.FIND_PHONE)),
            Ls05Protocol.parse6002(b(0x12, 0x0A))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.STOP_FIND_PHONE)),
            Ls05Protocol.parse6002(b(0x12, 0x0A, 0x00))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.VOLUME_UP)),
            Ls05Protocol.parse6002(b(0x12, 0x0D))
        )
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.VOLUME_DOWN)),
            Ls05Protocol.parse6002(b(0x12, 0x0E))
        )
        assertNull(Ls05Protocol.parse6002(b(0x12, 0x02))) // LS02 hang-up is not an LS05-1 key
    }

    @Test fun cameraShutter() {
        assertEquals(
            listOf(WatchAction(WatchAction.Kind.CAMERA_SHUTTER)),
            Ls05Protocol.parse6002(b(0x0E, 0x02))
        )
        assertNull(Ls05Protocol.parse6002(b(0x0E, 0x01))) // only the shutter is a camera key
    }

    @Test fun findWatchAndWatchSettings() {
        assertArrayEquals(b(0x06, 0x00, 0x00, 0x00, 0x01, 0x02, 0x07, 0x01), Ls05Protocol.buildFindWatch(true))
        assertArrayEquals(b(0x06, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00), Ls05Protocol.buildFindWatch(false))
        assertArrayEquals(
            b(0x14, 0x01, 0x3C, 0x02, 0x05, 0x00, 0x00, 0x09, 0x00, 0x12, 0x00, 0x01),
            Ls05Protocol.buildSedentaryReminder(true, 60, 9, 0, 18, 0, skipLunch = true)
        )
        assertArrayEquals(
            b(0x15, 0x00, 0x16, 0x00, 0x07, 0x00, 0x01),
            Ls05Protocol.buildDoNotDisturb(true, 22, 0, 7, 0)
        )
    }

    @Test fun subscribeHelloAndUnknown() {
        assertEquals(emptyList<SensorData>(), Ls05Protocol.parse6002(b(0x1C)))
        assertNull(Ls05Protocol.parse6002(b(0x77, 1, 2)))
        assertNull(Ls05Protocol.parse6002(byteArrayOf()))
    }

    @Test fun mtuPayloadSizing() {
        assertEquals(20, Ls05Protocol.maxPayloadBytes(23))
        assertEquals(512, Ls05Protocol.maxPayloadBytes(517)) // 517-3, capped at the 512 attribute limit
        assertEquals(1, Ls05Protocol.maxPayloadBytes(0))
    }

    @Test fun watchFaceUploadCommands() {
        assertArrayEquals(b(0x1A, 0x02), Ls05Protocol.buildWatchFaceUploadStart())
        assertArrayEquals(b(0x1A, 0x03, 0x00), Ls05Protocol.buildWatchFaceUploadEnd())
    }

    @Test fun watchFacePacketSizeUsesWantAndMtu() {
        assertEquals(125, Ls05Protocol.watchFacePacketSize(null, 247))
        assertEquals(244, Ls05Protocol.watchFacePacketSize(512, 247))
        assertEquals(20, Ls05Protocol.watchFacePacketSize(128, 23))
        assertEquals(125, Ls05Protocol.watchFacePacketSize(0, 247))
    }

    @Test fun splitWatchFaceNeverCrossesBlocks() {
        val file = ByteArray(10_000) { it.toByte() }
        val parts = Ls05Protocol.splitWatchFace(file, 125)
        assertArrayEquals(file, parts.fold(ByteArray(0)) { acc, p -> acc + p })
        var pos = 0
        for (p in parts) {
            assertTrue(p.size in 1..125)
            assertEquals(pos / 4096, (pos + p.size - 1) / 4096)
            pos += p.size
        }
        assertEquals(33, parts.take(33).size)
        assertEquals(List(32) { 125 } + 96, parts.take(33).map { it.size })
        assertEquals(4096, parts.take(33).sumOf { it.size })
        assertTrue(Ls05Protocol.splitWatchFace(ByteArray(0), 125).isEmpty())
    }

    @Test fun watchFacePacketHasBigEndianIndex() {
        assertArrayEquals(b(0x1B, 0x01, 0x02, 0x09), Ls05Protocol.buildWatchFacePacket(0x0102, b(0x09)))
    }

    @Test fun watchFaceReplyDetection() {
        assertTrue(Ls05Protocol.isWatchFaceReply(b(0x1A, 0x02)))
        assertTrue(Ls05Protocol.isWatchFaceReply(b(0x26, 0x03, 0x04)))
        assertFalse(Ls05Protocol.isWatchFaceReply(b(0x1A)))
        assertFalse(Ls05Protocol.isWatchFaceReply(b(0x25, 0x02)))
    }

    @Test fun uploadEstimateGrowsWithSizeAndShrinksWithMtu() {
        assertEquals(0L, Ls05Protocol.estimateWatchFaceUploadMs(0, 23))
        assertTrue(Ls05Protocol.estimateWatchFaceUploadMs(183_296, 23) > Ls05Protocol.estimateWatchFaceUploadMs(183_296, 247))
        assertTrue(Ls05Protocol.estimateWatchFaceUploadMs(200_000, 247) > Ls05Protocol.estimateWatchFaceUploadMs(100_000, 247))
    }

    @Test fun sleepFramesOn6102AreRecordedAndOtherFramesAreNot() {
        val record = Ls05Protocol.parse6102(b(0x1E, 1, 2, 3, 4, 5, 6))!!.single() as UndecodedHistory
        assertEquals(UndecodedHistory.Kind.SLEEP_RECORD, record.kind)
        assertEquals(UndecodedHistory.Kind.SLEEP_HEADER, (Ls05Protocol.parse6102(b(0x1D, 1))!!.single() as UndecodedHistory).kind)
        assertNull(Ls05Protocol.parse6102(b(0x1A, 0x03, 0x00)))
    }

    @Test fun rawSendRefusesFactoryResetAndPowerOff() {
        assertNotNull(Ls05Protocol.rawSendRefusal(b(0x07, 0x00), boundUserId = 42))
        assertNotNull(Ls05Protocol.rawSendRefusal(b(0x17, 0x11), boundUserId = 42))
        assertNotNull(Ls05Protocol.rawSendRefusal(b(0x07), boundUserId = null))
    }

    @Test fun rawSendAllowsOnlyTheAppsOwnBind() {
        assertNull(Ls05Protocol.rawSendRefusal(Ls05Protocol.buildBind(42), boundUserId = 42))
        assertNotNull(Ls05Protocol.rawSendRefusal(Ls05Protocol.buildBind(43), boundUserId = 42))
        assertNotNull(Ls05Protocol.rawSendRefusal(Ls05Protocol.buildBind(42), boundUserId = null))
        assertNotNull(Ls05Protocol.rawSendRefusal(b(0x20, 0x02), boundUserId = 42))
    }

    @Test fun rawSendAllowsOrdinaryCommands() {
        assertNull(Ls05Protocol.rawSendRefusal(b(0x03), boundUserId = null))
        assertNull(Ls05Protocol.rawSendRefusal(b(0x1A, 0x01), boundUserId = 42))
        assertNull(Ls05Protocol.rawSendRefusal(ByteArray(0), boundUserId = null))
    }

    @Test
    fun utcOffsetHoursKeepsWholeHourZones() {
        assertEquals(-5, Ls05Protocol.utcOffsetHours(-5 * 3600))
        assertEquals(14, Ls05Protocol.utcOffsetHours(14 * 3600))
        assertEquals(0, Ls05Protocol.utcOffsetHours(0))
    }

    @Test
    fun utcOffsetHoursTruncatesHalfHourZonesTowardZero() {
        assertEquals(5, Ls05Protocol.utcOffsetHours(5 * 3600 + 1800))
        assertEquals(-3, Ls05Protocol.utcOffsetHours(-(3 * 3600 + 1800)))
        assertEquals(5, Ls05Protocol.utcOffsetHours(5 * 3600 + 2700))
    }
}
