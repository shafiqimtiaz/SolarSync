package com.solarsync.app.domain

import com.solarsync.app.data.entity.SleepFrameEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class SleepStage { DEEP, LIGHT, AWAKE, REM }

data class SleepStageSpan(val startMs: Long, val endMs: Long, val stage: SleepStage)

data class SleepNight(
    val date: LocalDate,
    val startMs: Long,
    val endMs: Long,
    val spans: List<SleepStageSpan>,
    val deepMin: Int,
    val lightMin: Int,
    val remMin: Int,
    val awakeMin: Int
) {
    val asleepMin: Int get() = deepMin + lightMin + remMin
}

/**
 * Decodes stored LS05-1 sleep frames (0x1D header, 0x1E records) using the layout of the related
 * GloryFit watches. NOT confirmed on an LS05: frames that do not fit the layout are skipped.
 */
object SleepDecoder {
    const val NIGHT_GAP_MS = 60 * 60_000L
    private const val MAX_DURATION_MIN = 720
    private const val RECORD_SIZE = 6

    fun decodeSpans(frames: List<SleepFrameEntity>, zone: ZoneId = ZoneId.systemDefault()): List<SleepStageSpan> {
        val spans = LinkedHashSet<SleepStageSpan>()
        var sessionDate: LocalDate? = null
        var pastMidnight = false
        for (frame in frames) {
            val bytes = parseHex(frame.hex) ?: continue
            when (bytes.firstOrNull()) {
                0x1D -> {
                    if (bytes.size >= 2 && bytes[1] == 0x02) {
                        sessionDate = null
                        continue
                    }
                    val date = parseHeaderDate(bytes) ?: continue
                    sessionDate = date
                    pastMidnight = false
                }
                0x1E -> {
                    val date = sessionDate ?: continue
                    val records = parseRecords(bytes) ?: continue
                    for (r in records) {
                        if (r.hour <= 12) pastMidnight = true
                        val day = if (r.hour > 12 && !pastMidnight) date.minusDays(1) else date
                        val start = LocalDateTime.of(day, java.time.LocalTime.of(r.hour, r.minute))
                            .atZone(zone).toInstant().toEpochMilli()
                        spans += SleepStageSpan(start, start + r.minutes * 60_000L, r.stage)
                    }
                }
            }
        }
        val sorted = spans.sortedWith(compareBy({ it.startMs }, { it.endMs }))
        val result = ArrayList<SleepStageSpan>(sorted.size)
        var cursor = Long.MIN_VALUE
        for (s in sorted) {
            val start = maxOf(s.startMs, cursor)
            if (s.endMs <= start) continue
            result += s.copy(startMs = start)
            cursor = s.endMs
        }
        return result
    }

    fun decodeNights(frames: List<SleepFrameEntity>, zone: ZoneId = ZoneId.systemDefault()): List<SleepNight> =
        groupNights(decodeSpans(frames, zone), zone)

    fun groupNights(spans: List<SleepStageSpan>, zone: ZoneId = ZoneId.systemDefault()): List<SleepNight> {
        val groups = ArrayList<MutableList<SleepStageSpan>>()
        var groupEnd = Long.MIN_VALUE
        for (s in spans.sortedBy { it.startMs }) {
            if (groups.isEmpty() || s.startMs - groupEnd > NIGHT_GAP_MS) groups += mutableListOf(s) else groups.last() += s
            groupEnd = if (groups.last().size == 1) s.endMs else maxOf(groupEnd, s.endMs)
        }
        return groups.map { g ->
            fun minutes(stage: SleepStage) = g.filter { it.stage == stage }.sumOf { ((it.endMs - it.startMs) / 60_000L).toInt() }
            val end = g.maxOf { it.endMs }
            SleepNight(
                date = java.time.Instant.ofEpochMilli(end).atZone(zone).toLocalDate(),
                startMs = g.first().startMs,
                endMs = end,
                spans = g,
                deepMin = minutes(SleepStage.DEEP),
                lightMin = minutes(SleepStage.LIGHT),
                remMin = minutes(SleepStage.REM),
                awakeMin = minutes(SleepStage.AWAKE)
            )
        }
    }

    private class Record(val hour: Int, val minute: Int, val stage: SleepStage, val minutes: Int)

    private fun parseHex(hex: String): IntArray? {
        val parts = hex.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        return IntArray(parts.size) { parts[it].toIntOrNull(16)?.takeIf { v -> v in 0..255 } ?: return null }
    }

    private fun plausibleDate(year: Int, month: Int, day: Int): LocalDate? {
        if (year !in 2020..2100 || month !in 1..12 || day !in 1..31) return null
        return try { LocalDate.of(year, month, day) } catch (_: java.time.DateTimeException) { null }
    }

    private fun parseHeaderDate(b: IntArray): LocalDate? {
        if (b.size >= 6 && b[1] == 0x01) {
            plausibleDate((b[2] shl 8) or b[3], b[4], b[5])?.let { return it }
        }
        if (b.size >= 5) return plausibleDate((b[1] shl 8) or b[2], b[3], b[4])
        return null
    }

    private fun parseRecords(b: IntArray): List<Record>? {
        if (b.size < 1 + RECORD_SIZE || (b.size - 1) % RECORD_SIZE != 0) return null
        val out = ArrayList<Record>((b.size - 1) / RECORD_SIZE)
        var i = 1
        while (i < b.size) {
            val hour = b[i]
            val minute = b[i + 1]
            val stage = when (b[i + 2]) {
                1 -> SleepStage.DEEP
                2 -> SleepStage.LIGHT
                3 -> SleepStage.AWAKE
                4 -> SleepStage.REM
                else -> return null
            }
            val minutes = (b[i + 4] shl 8) or b[i + 5]
            if (hour !in 0..23 || minute !in 0..59 || minutes !in 1..MAX_DURATION_MIN) return null
            out += Record(hour, minute, stage, minutes)
            i += RECORD_SIZE
        }
        return out
    }
}
