package com.solarsync.app.ble

import java.time.LocalDateTime
import java.time.ZoneId

/** Decoded watch events. Timestamps are epoch millis in the phone's zone (the watch sends local wall time). */
sealed class SensorData {
    /** [timestamp] is null for live readings (stamp them on arrival). */
    data class HeartRate(val bpm: Int, val timestamp: Long?, val live: Boolean) : SensorData()
    data class HeartRateSummary(val timestamp: Long, val maxHr: Int, val minHr: Int, val avgHr: Int) : SensorData()
    data class Battery(val percent: Int) : SensorData()
    data class Firmware(val version: String) : SensorData()

    /** Today's cumulative total from an LS05-1 live-steps frame (0x09). [dateTimestamp] is the
     *  start of that date; walk + run = total. Distance/kcal are NOT in the frame. */
    data class LiveSteps(val dateTimestamp: Long, val walkSteps: Int, val runSteps: Int, val totalSteps: Int) : SensorData()

    /** An LS05-1 history frame whose layout is NOT decoded yet (step history 0x0A, sleep
     *  0x1D/0x1E). [hex] is the raw frame, kept so it can be decoded later. Never invent
     *  steps/sleep stages from these. */
    data class UndecodedHistory(val kind: Kind, val hex: String) : SensorData() {
        enum class Kind { STEP_HISTORY, SLEEP_HEADER, SLEEP_RECORD }
    }

    /** LS05-1 watch-face query reply (0x1A 0x01). Upload format is NOT decoded. */
    data class WatchFaceInfo(val plateId: Long, val width: Int, val height: Int, val type: Int, val maxSizeBytes: Long) : SensorData()

    /** LS05-1 bind reply (0x20 0x04 <code>). */
    data class BindReply(val code: BindCode) : SensorData()
    /** LS02-only per-minute new steps (0x09 on LS02). On LS05-1, 0x09 is the live-steps
     *  cumulative total — see [LiveSteps]. */
    data class StepCount(val timestamp: Long, val steps: Int) : SensorData()

    /** Per-hour totals (0xB2 / 0x0A / 0xB1). [hourTimestamp] is the start of the hour. */
    data class StepHistory(
        val hourTimestamp: Long,
        val totalSteps: Int,
        val runSteps: Int,
        val walkSteps: Int
    ) : SensorData()

    data class WatchAction(val kind: Kind) : SensorData() {
        enum class Kind { FIND_PHONE, STOP_FIND_PHONE, PLAY_PAUSE, NEXT, PREVIOUS, HANG_UP, VOLUME_UP, VOLUME_DOWN, CAMERA_SHUTTER }
    }

    data class SportStart(val kind: Int, val name: String) : SensorData()
    data class SportEnd(val kind: Int, val name: String) : SensorData()
    data class SilentMode(val enabled: Boolean) : SensorData()
}

enum class Gender(val code: Int) { MALE(1), FEMALE(2) }

data class WeatherDay(val type: Int, val maxTemp: Int, val minTemp: Int)

data class WeatherForecast(
    val type: Int,
    val currentTemp: Int,
    val maxTemp: Int,
    val minTemp: Int,
    /** Exactly the next three days. */
    val nextDays: List<WeatherDay>
)

/** Pure (no Android dependencies) LS02 protocol parsing and command building.
 *  LS02 ONLY ("Haylou Smart Watch 2"). Do NOT send these IDs to an LS05-1 — see
 *  [Ls05Protocol] for the LS05-1 command set. [HaylouConnectionManager] routes by
 *  [WatchModel] so LS02 code runs only when the watch identifies as LS02. */
object LsProtocol {

    const val MAX_WRITE_SIZE = 48
    const val MAX_ALERT_CHARS = 120

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.u16(i: Int) = (u(i) shl 8) or u(i + 1)

    private val SPORT_NAMES = mapOf(
        0x01 to "Jogging", 0x02 to "Biking", 0x08 to "Climbing", 0x09 to "Fast running",
        0x0A to "Basketball", 0x0B to "Football", 0x12 to "Spinning", 0x13 to "Yoga",
        0x15 to "Indoor running", 0x16 to "Gymnastics", 0x17 to "Rowing", 0x19 to "Integrated training"
    )

    fun sportName(kind: Int): String = SPORT_NAMES[kind] ?: "Sport 0x%02X".format(kind)

    /** Command ids on the general channel that are only acknowledgements/echoes of our requests. */
    private val GENERAL_ACK_IDS = setOf(0x01, 0x04, 0x05, 0x07, 0x0F, 0x11, 0x1C, 0x20, 0x33)

    /** Epoch millis for a watch wall-clock time (+ optional extra minutes); null if implausible. */
    fun timestamp(year: Int, month: Int, day: Int, hour: Int, minute: Int, plusMinutes: Int = 0): Long? {
        if (year !in 2000..2100) return null
        return try {
            LocalDateTime.of(year, month, day, hour, minute)
                .plusMinutes(plusMinutes.toLong())
                .atZone(ZoneId.systemDefault())
                .toInstant().toEpochMilli()
        } catch (e: java.time.DateTimeException) {
            null
        }
    }

    // ---- Parsing ----

    /**
     * Parse a notification from the general characteristic (33f2).
     * Returns null if no parser matched (unknown packet); an empty list if it was recognised but carries no data.
     */
    fun parseGeneral(d: ByteArray): List<SensorData>? {
        if (d.isEmpty()) return null
        return when (d.u(0)) {
            0xA2 -> if (d.size >= 2) listOf(SensorData.Battery(d.u(1))) else null
            0xA1 -> listOf(SensorData.Firmware(String(d, 1, d.size - 1, Charsets.US_ASCII).trim { it == '\u0000' || it.isWhitespace() }))
            0xE5 -> parseLiveHr(d)
            0xB2, 0xB1 -> parseStepEntryPacket(d)
            0xD1 -> parsePulse(d)
            0xBE -> parseSilent(d)
            0xFD -> parseSport(d)
            in GENERAL_ACK_IDS -> emptyList()
            else -> null
        }
    }

    /** Parse a notification from the data characteristic (6002); same return contract as [parseGeneral]. */
    fun parseData(d: ByteArray): List<SensorData>? {
        if (d.isEmpty()) return null
        return when (d.u(0)) {
            0x18 -> parseHeartRate18(d)
            0xF7 -> parseHrSub(d)
            0x16 -> parseHrSub(d) ?: parseLiveHr(d)
            0x0A, 0xB1 -> parseStepEntryPacket(d)
            0x09 -> parseMinuteSteps(d)
            0x12 -> parsePulse(d)
            else -> null
        }
    }

    /** [id, 0x11|0x00, unk, hr] live reading (0xE5 on general, 0x16 on data). */
    private fun parseLiveHr(d: ByteArray): List<SensorData>? {
        if (d.size < 2) return null
        val sub = d.u(1)
        if (sub != 0x11 && sub != 0x00) return null
        if (d.size < 4) return emptyList() // menu enter/leave/move-down markers
        val hr = d.u(3)
        return if (hr in 1..254) listOf(SensorData.HeartRate(hr, null, live = true)) else emptyList()
    }

    /** [id, 04, yy yy m d h min max min avg] and [id, 03, yy yy m d h min hr]. */
    private fun parseHrSub(d: ByteArray): List<SensorData>? {
        if (d.size < 2) return null
        return when (d.u(1)) {
            0x04 -> {
                if (d.size < 11) return null
                val ts = timestamp(d.u16(2), d.u(4), d.u(5), d.u(6), d.u(7)) ?: return null
                listOf(SensorData.HeartRateSummary(ts, d.u(8), d.u(9), d.u(10)))
            }
            0x03 -> {
                if (d.size < 9) return null
                val ts = timestamp(d.u16(2), d.u(4), d.u(5), d.u(6), d.u(7)) ?: return null
                val hr = d.u(8)
                if (hr in 1..254) listOf(SensorData.HeartRate(hr, ts, live = false)) else emptyList()
            }
            else -> null
        }
    }

    /**
     * 0x18 on the data channel. Sub-ids 01/02 (enable/disable echo), 03, 04, FD are sub-ids; the history
     * entries have no sub-id and start with the year's high byte (0x07 for 20xx), so any second byte >= 0x07
     * with enough bytes is an entry: [18, year(2), month, day, hour, hr[12]].
     */
    private fun parseHeartRate18(d: ByteArray): List<SensorData>? {
        if (d.size < 2) return null
        val b1 = d.u(1)
        if (b1 == 0xFD) return emptyList()
        if (b1 >= 0x07) {
            if (d.size < 18) return null
            val year = d.u16(1)
            val out = ArrayList<SensorData>()
            if (timestamp(year, d.u(3), d.u(4), d.u(5), 0) == null) return null
            for (i in 0 until 12) {
                val hr = d.u(6 + i)
                if (hr == 0xFF || hr == 0) continue
                val ts = timestamp(year, d.u(3), d.u(4), d.u(5), 0, plusMinutes = i * 10) ?: continue
                out.add(SensorData.HeartRate(hr, ts, live = false))
            }
            return out
        }
        return when (b1) {
            0x01, 0x02 -> emptyList()
            else -> parseHrSub(d)
        }
    }

    /** Step entry layout shared by 0xB2 / 0x0A / 0xB1 (no sub-id); [id, FD, ..] ends the list. */
    private fun parseStepEntryPacket(d: ByteArray): List<SensorData>? {
        if (d.size < 2) return null
        if (d.u(1) == 0xFD) return emptyList()
        if (d.size < 18) return null
        val ts = timestamp(d.u16(1), d.u(3), d.u(4), d.u(5), 0) ?: return null
        return listOf(SensorData.StepHistory(ts, d.u16(6), d.u16(11), d.u16(16)))
    }

    /** 0x09: [09, yy yy, m, d, h, min, count, ...]. */
    private fun parseMinuteSteps(d: ByteArray): List<SensorData>? {
        if (d.size < 8) return null
        val ts = timestamp(d.u16(1), d.u(3), d.u(4), d.u(5), d.u(6)) ?: return null
        val count = d.u(7)
        return if (count > 0) listOf(SensorData.StepCount(ts, count)) else emptyList()
    }

    private fun parsePulse(d: ByteArray): List<SensorData>? {
        if (d.size < 2) return null
        val kind = when (d.u(1)) {
            0x0A -> SensorData.WatchAction.Kind.FIND_PHONE
            0x07 -> SensorData.WatchAction.Kind.PLAY_PAUSE
            0x08 -> SensorData.WatchAction.Kind.NEXT
            0x09 -> SensorData.WatchAction.Kind.PREVIOUS
            0x02 -> SensorData.WatchAction.Kind.HANG_UP
            else -> return null
        }
        return listOf(SensorData.WatchAction(kind))
    }

    private fun parseSilent(d: ByteArray): List<SensorData>? {
        if (d.size < 3 || d.u(1) != 0x02) return null
        return when (d.u(2)) {
            0x00 -> listOf(SensorData.SilentMode(true))
            0x08 -> listOf(SensorData.SilentMode(false))
            else -> null
        }
    }

    private fun parseSport(d: ByteArray): List<SensorData>? {
        if (d.size < 3) return null
        val kind = d.u(2)
        return when (d.u(1)) {
            0x11 -> listOf(SensorData.SportStart(kind, sportName(kind)))
            0x00 -> listOf(SensorData.SportEnd(kind, sportName(kind)))
            else -> null
        }
    }

    // ---- Command building ----

    fun buildDisplayFormat(metric: Boolean, is24h: Boolean): ByteArray =
        byteArrayOf(0x01, if (metric) 0x01 else 0x02, if (is24h) 0x01 else 0x02)

    fun buildUserInfo(
        heightCm: Int, weightKg: Int, screenTimeoutSec: Int, stepGoal: Int,
        liftWrist: Boolean, age: Int, gender: Gender
    ): ByteArray {
        val goal = stepGoal.coerceIn(0, 0xFFFF)
        return byteArrayOf(
            0x05, 0x00,
            heightCm.coerceIn(0, 255).toByte(),
            0x00,
            weightKg.coerceIn(0, 255).toByte(),
            screenTimeoutSec.coerceIn(0, 255).toByte(),
            0x00, 0x00,
            (goal shr 8).toByte(), goal.toByte(),
            if (liftWrist) 0x01 else 0x00,
            0xA0.toByte(), 0x00,
            age.coerceIn(0, 255).toByte(),
            gender.code.toByte(),
            0x00, 0x01, 0x01, 0x28
        )
    }

    private fun temp(t: Int) = t.coerceIn(0, 255).toByte()

    /** Two packets: today (date 0x01) and the following three days (date 0x02). */
    fun buildWeather(w: WeatherForecast): List<ByteArray> {
        val today = byteArrayOf(0x11, 0x01, w.type.coerceIn(0, 255).toByte(), 0x00, temp(w.currentTemp), temp(w.maxTemp), temp(w.minTemp))
        val next = ByteArray(14)
        next[0] = 0x11
        next[1] = 0x02
        for (i in 0 until 3) {
            val day = w.nextDays.getOrNull(i) ?: w.nextDays.lastOrNull() ?: WeatherDay(w.type, w.maxTemp, w.minTemp)
            next[2 + i * 4] = day.type.coerceIn(0, 255).toByte()
            next[3 + i * 4] = 0x00
            next[4 + i * 4] = temp(day.maxTemp)
            next[5 + i * 4] = temp(day.minTemp)
        }
        return listOf(today, next)
    }

    fun buildHeartRateMonitoring(enabled: Boolean): ByteArray = byteArrayOf(0x18, if (enabled) 0x01 else 0x02)

    /** Alert batches: first [0F 00 type len ...], then [0F idx ...], then the [0F FD] finaliser. */
    fun buildAlert(type: Int, text: String): List<ByteArray> {
        val bytes = text.take(MAX_ALERT_CHARS).toByteArray(Charsets.UTF_16BE)
        val packets = ArrayList<ByteArray>()
        val firstCap = MAX_WRITE_SIZE - 4
        val first = bytes.copyOfRange(0, minOf(bytes.size, firstCap))
        packets.add(byteArrayOf(0x0F, 0x00, type.toByte(), bytes.size.toByte()) + first)
        var offset = first.size
        var idx = 1
        val restCap = MAX_WRITE_SIZE - 2
        while (offset < bytes.size) {
            val end = minOf(bytes.size, offset + restCap)
            packets.add(byteArrayOf(0x0F, idx.toByte()) + bytes.copyOfRange(offset, end))
            offset = end
            idx++
        }
        packets.add(byteArrayOf(0x0F, 0xFD.toByte()))
        return packets
    }
}
