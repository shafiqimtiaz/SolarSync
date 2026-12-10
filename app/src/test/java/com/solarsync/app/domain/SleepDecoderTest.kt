package com.solarsync.app.domain

import com.solarsync.app.data.entity.SleepFrameEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SleepDecoderTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun hex(vararg b: Int) = b.joinToString(" ") { "%02X".format(it) }
    private fun frame(ts: Long, vararg b: Int) =
        SleepFrameEntity(timestamp = ts, kind = if (b[0] == 0x1D) "SLEEP_HEADER" else "SLEEP_RECORD", hex = hex(*b))
    private fun header(year: Int, month: Int, day: Int, n: Int = 1) =
        frame(0, 0x1D, 0x01, year shr 8, year and 0xFF, month, day, n)
    private fun headerNoSub(year: Int, month: Int, day: Int) =
        frame(0, 0x1D, year shr 8, year and 0xFF, month, day, 1)
    private fun rec(hour: Int, minute: Int, stage: Int, minutes: Int) =
        intArrayOf(hour, minute, stage, 0, minutes shr 8, minutes and 0xFF)
    private fun records(vararg r: IntArray) = frame(0, 0x1E, *r.flatMap { it.toList() }.toIntArray())
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    private fun spans(vararg f: SleepFrameEntity) = SleepDecoder.decodeSpans(f.toList(), zone)

    @Test fun decodesHeaderWithSubByteAndPreviousDayEvening() {
        val s = spans(header(2025, 3, 15), records(rec(23, 0, 2, 60), rec(0, 0, 1, 90)))
        assertEquals(
            listOf(
                SleepStageSpan(ms(2025, 3, 14, 23, 0), ms(2025, 3, 15, 0, 0), SleepStage.LIGHT),
                SleepStageSpan(ms(2025, 3, 15, 0, 0), ms(2025, 3, 15, 1, 30), SleepStage.DEEP)
            ),
            s
        )
    }

    @Test fun decodesHeaderWithoutSubByte() {
        val s = spans(headerNoSub(2025, 3, 15), records(rec(22, 30, 4, 30)))
        assertEquals(listOf(SleepStageSpan(ms(2025, 3, 14, 22, 30), ms(2025, 3, 14, 23, 0), SleepStage.REM)), s)
    }

    @Test fun eveningRecordAfterMidnightRecordStaysOnSessionDate() {
        val s = spans(header(2025, 3, 15), records(rec(1, 0, 2, 30)), records(rec(13, 0, 3, 10)))
        assertEquals(ms(2025, 3, 15, 13, 0), s.last().startMs)
    }

    @Test fun mapsAllStages() {
        val s = spans(header(2025, 3, 15), records(rec(1, 0, 1, 10), rec(1, 10, 2, 10), rec(1, 20, 3, 10), rec(1, 30, 4, 10)))
        assertEquals(listOf(SleepStage.DEEP, SleepStage.LIGHT, SleepStage.AWAKE, SleepStage.REM), s.map { it.stage })
    }

    @Test fun recordsWithoutHeaderAreIgnored() {
        assertTrue(spans(records(rec(1, 0, 2, 30))).isEmpty())
    }

    @Test fun endHeaderStopsSession() {
        val s = spans(header(2025, 3, 15), frame(0, 0x1D, 0x02), records(rec(1, 0, 2, 30)))
        assertTrue(s.isEmpty())
    }

    @Test fun implausibleHeaderDateIsIgnored() {
        assertTrue(spans(frame(0, 0x1D, 0x01, 0x07, 0xE9, 13, 1, 1), records(rec(1, 0, 2, 30))).isEmpty())
        assertTrue(spans(frame(0, 0x1D, 0x01, 0x07, 0xE9, 2, 31, 1), records(rec(1, 0, 2, 30))).isEmpty())
        assertTrue(spans(frame(0, 0x1D, 0x01, 0x03, 0xE8, 1, 1, 1), records(rec(1, 0, 2, 30))).isEmpty())
    }

    @Test fun invalidRecordDropsWholeFrame() {
        val h = header(2025, 3, 15)
        assertTrue(spans(h, records(rec(1, 0, 2, 30), rec(24, 0, 2, 30))).isEmpty())
        assertTrue(spans(h, records(rec(1, 0, 2, 30), rec(1, 60, 2, 30))).isEmpty())
        assertTrue(spans(h, records(rec(1, 0, 2, 30), rec(2, 0, 5, 30))).isEmpty())
        assertTrue(spans(h, records(rec(1, 0, 0, 30))).isEmpty())
        assertTrue(spans(h, records(rec(1, 0, 2, 0))).isEmpty())
        assertTrue(spans(h, records(rec(1, 0, 2, 721))).isEmpty())
        assertEquals(1, spans(h, records(rec(1, 0, 2, 720))).size)
    }

    @Test fun invalidFrameDoesNotAffectValidOnes() {
        val s = spans(header(2025, 3, 15), records(rec(1, 0, 2, 30), rec(99, 0, 2, 30)), records(rec(2, 0, 1, 30)))
        assertEquals(1, s.size)
        assertEquals(SleepStage.DEEP, s.single().stage)
    }

    @Test fun badLengthAndGarbageFramesAreIgnored() {
        val h = header(2025, 3, 15)
        assertTrue(spans(h, frame(0, 0x1E, 1, 0, 2, 0, 0)).isEmpty())
        assertTrue(spans(h, frame(0, 0x1E)).isEmpty())
        assertTrue(spans(h, SleepFrameEntity(timestamp = 0, kind = "SLEEP_RECORD", hex = "zz")).isEmpty())
    }

    @Test fun identicalNightResentIsDeduplicated() {
        val night = arrayOf(header(2025, 3, 15), records(rec(23, 0, 2, 60), rec(0, 0, 1, 90)))
        val s = spans(*night, *night)
        assertEquals(2, s.size)
        assertEquals(1, SleepDecoder.groupNights(s, zone).size)
        assertEquals(150, SleepDecoder.groupNights(s, zone).single().asleepMin)
    }

    @Test fun overlappingSpansAreTrimmed() {
        val s = spans(header(2025, 3, 15), records(rec(1, 0, 2, 60), rec(1, 30, 1, 60)))
        assertEquals(ms(2025, 3, 15, 2, 0), s[0].endMs)
        assertEquals(ms(2025, 3, 15, 2, 0), s[1].startMs)
        assertEquals(ms(2025, 3, 15, 2, 30), s[1].endMs)
    }

    @Test fun gapOfAnHourJoinsAndLongerGapSplits() {
        val joined = SleepDecoder.groupNights(
            listOf(
                SleepStageSpan(ms(2025, 3, 15, 1, 0), ms(2025, 3, 15, 2, 0), SleepStage.LIGHT),
                SleepStageSpan(ms(2025, 3, 15, 3, 0), ms(2025, 3, 15, 4, 0), SleepStage.DEEP)
            ), zone
        )
        assertEquals(1, joined.size)
        val split = SleepDecoder.groupNights(
            listOf(
                SleepStageSpan(ms(2025, 3, 15, 1, 0), ms(2025, 3, 15, 2, 0), SleepStage.LIGHT),
                SleepStageSpan(ms(2025, 3, 15, 3, 1), ms(2025, 3, 15, 4, 0), SleepStage.DEEP)
            ), zone
        )
        assertEquals(2, split.size)
    }

    @Test fun nightTotalsAndDateKeyedByWakeDay() {
        val nights = SleepDecoder.decodeNights(
            listOf(
                header(2025, 3, 15),
                records(rec(23, 0, 2, 120), rec(1, 0, 1, 60), rec(2, 0, 4, 45), rec(2, 45, 3, 15), rec(3, 0, 2, 30))
            ),
            zone
        )
        val n = nights.single()
        assertEquals(java.time.LocalDate.of(2025, 3, 15), n.date)
        assertEquals(ms(2025, 3, 14, 23, 0), n.startMs)
        assertEquals(ms(2025, 3, 15, 3, 30), n.endMs)
        assertEquals(60, n.deepMin)
        assertEquals(150, n.lightMin)
        assertEquals(45, n.remMin)
        assertEquals(15, n.awakeMin)
        assertEquals(255, n.asleepMin)
    }

    @Test fun twoNightsAreSeparate() {
        val nights = SleepDecoder.decodeNights(
            listOf(
                header(2025, 3, 15), records(rec(23, 0, 2, 120)),
                header(2025, 3, 16), records(rec(23, 30, 1, 60))
            ),
            zone
        )
        assertEquals(2, nights.size)
        assertEquals(java.time.LocalDate.of(2025, 3, 15), nights[0].date)
        assertEquals(java.time.LocalDate.of(2025, 3, 16), nights[1].date)
    }

    @Test fun noFramesNoNights() {
        assertTrue(SleepDecoder.decodeNights(emptyList(), zone).isEmpty())
    }

    @Test fun recordSplitAcrossFramesIsJoined() {
        val bytes = (rec(23, 0, 2, 60) + rec(0, 0, 1, 90) + rec(1, 30, 4, 20)).toList()
        val s = spans(
            header(2025, 3, 15),
            frame(0, 0x1E, *bytes.subList(0, 10).toIntArray()),
            frame(0, 0x1E, *bytes.subList(10, 18).toIntArray())
        )
        assertEquals(listOf(SleepStage.LIGHT, SleepStage.DEEP, SleepStage.REM), s.map { it.stage })
        assertEquals(ms(2025, 3, 14, 23, 0), s.first().startMs)
        assertEquals(ms(2025, 3, 15, 1, 50), s.last().endMs)
    }

    @Test fun nightThatDoesNotJoinKeepsFramesThatFitAlone() {
        val s = spans(header(2025, 3, 15), records(rec(1, 0, 2, 30)), frame(0, 0x1E, 1, 2, 3))
        assertEquals(listOf(SleepStageSpan(ms(2025, 3, 15, 1, 0), ms(2025, 3, 15, 1, 30), SleepStage.LIGHT)), s)
    }

    @Test fun ls05CaptureShapeDecodes() {
        val night = arrayOf(
            frame(0, 0x1D, 0x01, 0x07, 0xE9, 0x03, 0x0F, 0x01),
            frame(0, 0x1E, 0x01, 0x20, 0x02, 0x01, 0x00, 0x10),
            frame(0, 0x1D, 0x02)
        )
        val nights = SleepDecoder.decodeNights(listOf(frame(0, 0x1D, 0x01, 0x07, 0xE9, 0x03, 0x0E, 0x02), frame(0, 0x1D, 0x02), *night, *night), zone)
        val n = nights.single()
        assertEquals(ms(2025, 3, 15, 1, 32), n.startMs)
        assertEquals(16, n.lightMin)
        assertEquals(16, n.asleepMin)
    }
}
