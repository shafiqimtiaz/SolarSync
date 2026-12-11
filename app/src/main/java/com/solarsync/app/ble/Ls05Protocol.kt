package com.solarsync.app.ble

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * LS05-1 (Haylou Solar, advertised name "Haylou Solar", firmware RH192…) protocol.
 *
 * Primary source: eralpozcan/haylou-ls05 PROTOCOL.md — plain-byte protocol, tested on a real
 * LS05-1 (fw RH192IBV003006). It is NOT the LS02 protocol (XorTroll/ls02-re, "Haylou Smart
 * Watch 2"): same GATT UUID family, different command channel and different command IDs.
 *
 * - ONLY command channel: service 60ff, write-without-response on 6001, notify on 6002.
 *   Writes WITH response to 6001 fail ("Write Not Permitted"). Replies echo the command byte.
 * - 55ff / 33f1 is only a watch config blob on LS05-1, NOT the command channel.
 * - 61ff is secondary (MTU sync / watch-face data).
 * - Sensors: optical PPG heart rate + accelerometer ONLY. No SpO2, GPS, gyro, barometer,
 *   compass. Steps/distance/calories/sleep/workouts are software-derived. Do NOT build
 *   SpO2 or stress for LS05-1 (LS04 is the SpO2 model).
 * - Step history (0x0A): hourly 18-byte frames decoded with the layout the live-steps frame,
 *   the LS02 and GloryFit share; only frames whose total equals run + walk are taken, the
 *   rest stay raw as [SensorData.UndecodedHistory].
 * - Sleep (seen on a real LS05-1): `1d 01` is answered with `1d 01 YY YY MM DD <count>`, then
 *   `1e` records (`hh mm stage 01 <minutes u16>`, the GloryFit layout; they only reached the
 *   app once 6102 was read, so they likely come on 6102), then `1d 02`.
 *   Frames are stored raw and decoded by SleepDecoder.
 * - Dangerous commands 0x07 0x00 (factory reset) and 0x17 0x11 (power off) have NO
 *   builders here on purpose. Never send them except deliberately.
 * - MTU: default 23 -> 20-byte payload suffices (LS05-1 frames are <= 16/18 B). Call
 *   requestMtu(517) after discovery and size writes from onMtuChanged; never assume 517.
 *   The LS02 note of 48-byte writes does NOT apply to LS05-1.
 */
enum class WatchModel { LS05_1, LS02, UNKNOWN }

/**
 * Identify the watch before sending anything model-specific.
 * Advertised name wins; firmware prefix confirms it (RH192… = LS05-1 test unit,
 * RH208… = LS02 example). Anything else is [WatchModel.UNKNOWN]: send nothing
 * model-specific until the user identifies it.
 */
fun identifyWatchModel(advertisedName: String?, firmware: String?): WatchModel {
    when (advertisedName?.trim()) {
        "Haylou Solar" -> return WatchModel.LS05_1
        "Haylou Smart Watch 2" -> return WatchModel.LS02
    }
    val fw = firmware?.trim().orEmpty()
    return when {
        fw.startsWith("RH192") -> WatchModel.LS05_1
        fw.startsWith("RH208") -> WatchModel.LS02
        else -> WatchModel.UNKNOWN
    }
}

/** Reply codes to the LS05-1 bind command (0x20 0x02 + userId). */
enum class BindCode(val code: Int) {
    ALREADY_BOUND(1),
    CONFIRMED(2),
    WAIT(3),
    PROMPT_SHOWN(4),
    CANCELLED(5),
    UNKNOWN(-1);

    companion object {
        fun from(code: Int): BindCode = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class WeatherDay7(val type: Int, val maxTemp: Int, val minTemp: Int)

/** 7-day LS05-1 weather. [nextDays] is days 2-7 (exactly 6). pm25/airQuality are 0 when unfetched. */
data class WeatherForecast7Day(
    val type: Int,
    val currentTemp: Int,
    val maxTemp: Int,
    val minTemp: Int,
    val pm25: Int = 0,
    val airQuality: Int = 0,
    val city: String = "",
    val nextDays: List<WeatherDay7>
)

data class AlarmSlot(val slot: Int, val repeatMask: Int, val hour: Int, val minute: Int, val enabled: Boolean)

/** Notification type values for LS05-1 (0x0F). These differ from LS02's numbering. */
object Ls05NotificationType {
    const val CALL = 1
    const val SMS = 3
    const val GENERIC = 4
    const val WECHAT = 5
    const val FACEBOOK = 10
    const val TWITTER = 11
    const val INSTAGRAM = 13
    const val WHATSAPP = 15
    const val LINE = 16
    const val SKYPE = 18
    const val MESSENGER = 19
    const val VIBER = 20
    const val VK = 21
}

/** LS05-1 weather icon codes (PROTOCOL.md): 1 sun, 2 partly cloudy, 3 cloudy, 4 showers,
 *  5 thunderstorm, 6 sleet, 7 rain, 8 heavier rain, 0 unknown. Snow is sent as sleet. */
object Ls05WeatherType {
    const val SUN = 1
    const val PARTLY_CLOUDY = 2
    const val CLOUDY = 3
    const val SHOWERS = 4
    const val THUNDERSTORM = 5
    const val SLEET = 6
    const val RAIN = 7
    const val HEAVY_RAIN = 8
    const val UNKNOWN = 0
}

/** Language ids for 0x25 (sent, no visible effect observed yet). */
object Ls05Language {
    const val CHINESE = 1
    const val ENGLISH = 2
    const val KOREAN = 3
    const val JAPANESE = 4
    const val GERMAN = 5
    const val FRENCH = 7
    const val ITALIAN = 8
    const val PORTUGUESE = 9
    const val ARABIC = 10
    const val HINDI = 12
    const val POLISH = 13
    const val RUSSIAN = 14
    const val DUTCH = 15
    const val TURKISH = 16
    const val BENGALI = 17
    const val URDU = 18
    const val INDONESIAN = 19
    const val PUNJABI = 20
    const val THAI = 21
    const val CZECH = 22
    const val BELARUSIAN = 28
    const val UKRAINIAN = 88

    val NAMES: List<Pair<Int, String>> = listOf(
        CHINESE to "Chinese", ENGLISH to "English", KOREAN to "Korean", JAPANESE to "Japanese",
        GERMAN to "German", FRENCH to "French", ITALIAN to "Italian", PORTUGUESE to "Portuguese",
        ARABIC to "Arabic", HINDI to "Hindi", POLISH to "Polish", RUSSIAN to "Russian",
        DUTCH to "Dutch", TURKISH to "Turkish", BENGALI to "Bengali", URDU to "Urdu",
        INDONESIAN to "Indonesian", PUNJABI to "Punjabi", THAI to "Thai", CZECH to "Czech",
        BELARUSIAN to "Belarusian", UKRAINIAN to "Ukrainian"
    )
}

/** Pure (no Android dependencies) LS05-1 protocol parsing and command building. */
object Ls05Protocol {

    const val CMD_VERSION: Int = 0x02
    const val CMD_BATTERY: Int = 0x03
    const val CMD_SET_TIME: Int = 0x04
    const val CMD_ALARM: Int = 0x06
    /** DANGEROUS: factory reset. No builder exists on purpose. */
    const val CMD_FACTORY_RESET: Int = 0x07
    const val CMD_LIVE_STEPS: Int = 0x09
    const val CMD_STEP_HISTORY: Int = 0x0A
    const val CMD_CAMERA: Int = 0x0E
    const val CMD_NOTIFY: Int = 0x0F
    const val CMD_WEATHER: Int = 0x11
    const val CMD_MUSIC: Int = 0x12
    const val CMD_SEDENTARY: Int = 0x14
    const val CMD_DND: Int = 0x15
    const val CMD_LIVE_HR: Int = 0x16
    /** DANGEROUS: power off. No builder exists on purpose. */
    const val CMD_POWER_OFF: Int = 0x17
    const val CMD_HR_PUSH: Int = 0x18
    const val CMD_WATCH_FACE: Int = 0x1A
    const val CMD_SLEEP_HEADER: Int = 0x1D
    const val CMD_SLEEP_RECORD: Int = 0x1E
    const val CMD_BIND: Int = 0x20
    const val CMD_LANGUAGE: Int = 0x25
    /** Sent by the watch on 6002 when notifications are subscribed. */
    const val CMD_SUBSCRIBE_HELLO: Int = 0x1C

    /** LS05-1 notification frame caps (protocol, not MTU): first frame <= 16 B, next <= 18 B. */
    const val MAX_FIRST_NOTIFY_BYTES: Int = 16
    const val MAX_NEXT_NOTIFY_BYTES: Int = 18
    /** Notification text is truncated to 255 bytes (UTF-16BE). */
    const val MAX_NOTIFY_TEXT_BYTES: Int = 255
    const val DEFAULT_MTU: Int = 23

    /** Usable payload for a write-without-response at the negotiated MTU (ATT overhead is 3). */
    fun maxPayloadBytes(mtu: Int): Int = (mtu - 3).coerceIn(1, 512)

    /**
     * Human-readable name for an LS05-1 command byte, for the Bluetooth log (Phase 1).
     * Used only to label 60ff/6001/6002 traffic; unknown bytes are labelled UNKNOWN so an
     * unmapped opcode stands out in the log instead of passing silently. The two dangerous
     * commands are labelled as such — SolarSync never sends them (no builders exist).
     */
    fun opcodeName(cmd: Int): String = when (cmd) {
        CMD_VERSION -> "version"
        CMD_BATTERY -> "battery"
        CMD_SET_TIME -> "time"
        CMD_ALARM -> "alarm"
        CMD_FACTORY_RESET -> "factory reset (DANGEROUS)"
        CMD_LIVE_STEPS -> "live steps"
        CMD_STEP_HISTORY -> "step history (undecoded)"
        CMD_CAMERA -> "camera key"
        CMD_NOTIFY -> "notification"
        CMD_WEATHER -> "weather"
        CMD_MUSIC -> "music key"
        CMD_SEDENTARY -> "sedentary reminder"
        CMD_DND -> "do not disturb"
        CMD_LIVE_HR -> "live heart rate"
        CMD_POWER_OFF -> "power off (DANGEROUS)"
        CMD_HR_PUSH -> "heart-rate push"
        CMD_WATCH_FACE -> "watch face"
        CMD_SLEEP_HEADER -> "sleep header (undecoded)"
        CMD_SLEEP_RECORD -> "sleep record (undecoded)"
        CMD_BIND -> "bind"
        CMD_LANGUAGE -> "language"
        CMD_SUBSCRIBE_HELLO -> "subscribe hello"
        else -> "UNKNOWN opcode"
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.u16(i: Int) = (u(i) shl 8) or u(i + 1)
    private fun ByteArray.u32(i: Int) =
        ((u(i).toLong() shl 24) or (u(i + 1).toLong() shl 16) or (u(i + 2).toLong() shl 8) or u(i + 3).toLong())

    private fun ByteArray.toSpacedHex(): String =
        joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    // ---- Model helpers ----

    /** Android package -> LS05-1 notification type. Unknown apps are generic (4). */
    fun notificationTypeFor(packageName: String, isCall: Boolean): Int {
        if (isCall) return Ls05NotificationType.CALL
        return when (packageName) {
            "com.tencent.mm" -> Ls05NotificationType.WECHAT
            "com.facebook.orca" -> Ls05NotificationType.MESSENGER
            "com.facebook.katana" -> Ls05NotificationType.FACEBOOK
            "com.instagram.android" -> Ls05NotificationType.INSTAGRAM
            "com.twitter.android", "com.x.android" -> Ls05NotificationType.TWITTER
            "com.whatsapp" -> Ls05NotificationType.WHATSAPP
            "jp.naver.line.android" -> Ls05NotificationType.LINE
            "com.skype.raider" -> Ls05NotificationType.SKYPE
            "com.viber.voip" -> Ls05NotificationType.VIBER
            "com.vk.android" -> Ls05NotificationType.VK
            "com.google.android.apps.messaging", "com.samsung.android.messaging" ->
                Ls05NotificationType.SMS
            else -> Ls05NotificationType.GENERIC
        }
    }

    /** Translate an LS05-1 notification type to the closest LS02 alert type (LS02-gated path only). */
    fun toLs02AlertType(ls05Type: Int): Int = when (ls05Type) {
        Ls05NotificationType.CALL -> 0x00
        Ls05NotificationType.WECHAT -> 0x02
        Ls05NotificationType.FACEBOOK -> 0x05
        Ls05NotificationType.TWITTER -> 0x06
        Ls05NotificationType.WHATSAPP -> 0x07
        Ls05NotificationType.SKYPE -> 0x08
        Ls05NotificationType.MESSENGER -> 0x09
        Ls05NotificationType.LINE -> 0x0B
        Ls05NotificationType.INSTAGRAM -> 0x0D
        Ls05NotificationType.VIBER -> 0x0E
        else -> 0x04 // SMS, VK and anything unmapped -> LS02 generic
    }

    /** WMO weather code (Open-Meteo) -> LS05-1 icon code. Snow is sent as sleet (6). */
    fun ls05WeatherType(wmoCode: Int): Int = when (wmoCode) {
        0, 1 -> Ls05WeatherType.SUN
        2 -> Ls05WeatherType.PARTLY_CLOUDY
        3, 45, 48 -> Ls05WeatherType.CLOUDY
        80 -> Ls05WeatherType.SHOWERS
        95, 96, 99 -> Ls05WeatherType.THUNDERSTORM
        71, 73, 75, 77, 85, 86 -> Ls05WeatherType.SLEET
        51, 53, 55, 56, 57, 61, 63, 66, 81 -> Ls05WeatherType.RAIN
        65, 67, 82 -> Ls05WeatherType.HEAVY_RAIN
        else -> Ls05WeatherType.UNKNOWN
    }

    // ---- Bind (0x20, required first on every LS05-1 connection) ----

    /** `20 02 <userId u32 BE>`. The userId must be STABLE per install: binding with a
     *  different userId can factory-reset the watch. Never regenerate it. */
    fun buildBind(userId: Int): ByteArray = byteArrayOf(
        CMD_BIND.toByte(), 0x02,
        (userId ushr 24).toByte(), (userId ushr 16).toByte(),
        (userId ushr 8).toByte(), userId.toByte()
    )

    /**
     * Why Debug "Send raw" must not send the frame [data], or null when it may. Factory reset (0x07) and
     * power off (0x17) are never sent, and a bind (0x20) only as the app's own bind with [boundUserId]:
     * binding with another userId can factory-reset the watch.
     */
    fun rawSendRefusal(data: ByteArray, boundUserId: Int?): String? {
        if (data.isEmpty()) return null
        return when (data.u(0)) {
            CMD_FACTORY_RESET -> "Factory reset (07) is never sent"
            CMD_POWER_OFF -> "Power off (17) is never sent"
            CMD_BIND ->
                if (boundUserId != null && data.contentEquals(buildBind(boundUserId))) null
                else "Bind (20) is only sent with this app's own user id; another id can reset the watch"
            else -> null
        }
    }

    /** `20 04 <code>`: 1 already bound, 2 confirmed, 3 wait, 4 prompt ~35 s, 5 cancelled. */
    fun parseBindReply(d: ByteArray): BindCode? {
        if (d.size < 3 || d.u(0) != CMD_BIND || d.u(1) != 0x04) return null
        return BindCode.from(d.u(2))
    }

    // ---- Version / battery / time ----

    fun buildVersionRequest(): ByteArray = byteArrayOf(CMD_VERSION.toByte())

    fun parseVersion(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_VERSION || d.size < 2) return null
        val text = String(d, 1, d.size - 1, Charsets.US_ASCII)
            .trim { it == '\u0000' || it.isWhitespace() }
        return if (text.isEmpty()) emptyList() else listOf(SensorData.Firmware(text))
    }

    fun buildBatteryRequest(): ByteArray = byteArrayOf(CMD_BATTERY.toByte())

    fun parseBattery(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_BATTERY || d.size < 2) return null
        return listOf(SensorData.Battery(d.u(1)))
    }

    /**
     * The whole-hour UTC offset byte sent with [buildTime], from a zone offset in seconds.
     * The byte holds whole hours only, so half-hour zones are truncated toward zero
     * (India +5:30 sends 5, Newfoundland -3:30 sends -3). How the watch uses this byte is untested
     * in those zones; the hour and minute fields carry the local time either way.
     */
    fun utcOffsetHours(offsetSeconds: Int): Int = offsetSeconds / 3600

    /** `04 YY YY MM DD hh mm ss <utcOffsetHours>` (year u16 BE, last byte the zone's whole-hour UTC offset as a signed byte). */
    fun buildTime(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int, utcOffsetHours: Int = 0): ByteArray =
        byteArrayOf(
            CMD_SET_TIME.toByte(),
            (year shr 8).toByte(), year.toByte(),
            month.toByte(), day.toByte(), hour.toByte(), minute.toByte(), second.toByte(),
            utcOffsetHours.coerceIn(-12, 14).toByte()
        )

    /** `01 <metric ? 1 : 2> <24h ? 1 : 2>` */
    fun buildDisplayFormat(metric: Boolean, is24h: Boolean): ByteArray =
        byteArrayOf(0x01, if (metric) 0x01 else 0x02, if (is24h) 0x01 else 0x02)

    /** `18 <on ? 1 : 2>`. The watch acks with the same two bytes. */
    fun buildHeartRateAuto(enabled: Boolean): ByteArray =
        byteArrayOf(CMD_HR_PUSH.toByte(), if (enabled) 0x01 else 0x02)

    /**
     * 19-byte user profile: `05 height u16 weight u16 screenOnSec stepGoal u32 raiseToWake
     * hrHigh 00 age male lostWarning language metric hrLow`. [hrHigh] 255 and [hrLow] 0 mean "off".
     */
    fun buildUserProfile(
        heightCm: Int, weightKg: Int, screenOnSec: Int, stepGoal: Int, raiseToWake: Boolean,
        age: Int, male: Boolean, languageId: Int, metric: Boolean,
        hrHigh: Int = 255, hrLow: Int = 0, lostWarning: Boolean = false
    ): ByteArray {
        val height = heightCm.coerceIn(0, 0xFFFF)
        val weight = weightKg.coerceIn(0, 0xFFFF)
        val goal = stepGoal.coerceAtLeast(0)
        return byteArrayOf(
            0x05,
            (height shr 8).toByte(), height.toByte(),
            (weight shr 8).toByte(), weight.toByte(),
            screenOnSec.coerceIn(1, 255).toByte(),
            (goal ushr 24).toByte(), (goal ushr 16).toByte(), (goal ushr 8).toByte(), goal.toByte(),
            if (raiseToWake) 0x01 else 0x00,
            hrHigh.coerceIn(0, 255).toByte(),
            0x00,
            age.coerceIn(0, 255).toByte(),
            if (male) 0x01 else 0x00,
            if (lostWarning) 0x01 else 0x00,
            languageId.coerceIn(0, 255).toByte(),
            if (metric) 0x01 else 0x02,
            hrLow.coerceIn(0, 255).toByte()
        )
    }

    /** `"HSWT"` marks an LS05 watch-face file. */
    fun isWatchFaceFile(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'H'.code.toByte() && bytes[1] == 'S'.code.toByte() &&
            bytes[2] == 'W'.code.toByte() && bytes[3] == 'T'.code.toByte()

    /** The LS05 language id for a phone language tag such as "de"; [Ls05Language.ENGLISH] when unknown. */
    fun languageIdFor(languageTag: String): Int = when (languageTag.lowercase()) {
        "zh" -> Ls05Language.CHINESE
        "ko" -> Ls05Language.KOREAN
        "ja" -> Ls05Language.JAPANESE
        "de" -> Ls05Language.GERMAN
        "fr" -> Ls05Language.FRENCH
        "it" -> Ls05Language.ITALIAN
        "pt" -> Ls05Language.PORTUGUESE
        "ar" -> Ls05Language.ARABIC
        "hi" -> Ls05Language.HINDI
        "pl" -> Ls05Language.POLISH
        "ru" -> Ls05Language.RUSSIAN
        "nl" -> Ls05Language.DUTCH
        "tr" -> Ls05Language.TURKISH
        "bn" -> Ls05Language.BENGALI
        "ur" -> Ls05Language.URDU
        "id", "in" -> Ls05Language.INDONESIAN
        "pa" -> Ls05Language.PUNJABI
        "th" -> Ls05Language.THAI
        "cs" -> Ls05Language.CZECH
        "be" -> Ls05Language.BELARUSIAN
        "uk" -> Ls05Language.UKRAINIAN
        else -> Ls05Language.ENGLISH
    }

    // ---- Live steps (0x09) ----

    fun buildLiveStepsRequest(): ByteArray = byteArrayOf(CMD_LIVE_STEPS.toByte())

    /**
     * 18-byte reply: [09, year u16 BE, month, day, ...], walk = u16 BE [16..17],
     * run = u16 BE [11..12], total = walk + run. This is TODAY's cumulative total,
     * so it is stamped at the start of that date (hour/minute bytes are not decoded
     * in the public doc). Distance/kcal are NOT in the frame; the app derives them.
     *
     * Note: in PROTOCOL.md's own sample frame the bytes at [13]/[14] are 41/42 while
     * [11..12] is 0 — so run reads 0 there and total is 40, matching the sample's
     * "(40 steps)" annotation. The 41/42 bytes are undecoded (they look like the
     * LS02 layout's last-run/last-walk minute fields, not step counts). The offsets
     * above follow the doc's stated layout, not a guess from the sample.
     */
    fun parseLiveSteps(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_LIVE_STEPS || d.size < 18) return null
        val ts = LsProtocol.timestamp(d.u16(1), d.u(3), d.u(4), 0, 0) ?: return null
        val run = d.u16(11)
        val walk = d.u16(16)
        return listOf(SensorData.LiveSteps(ts, walk, run, walk + run))
    }

    // ---- Live heart rate (0x16) ----

    fun buildLiveHeartRateRequest(): ByteArray = byteArrayOf(CMD_LIVE_HR.toByte())

    /** `16 11 00 <bpm>` about once per second while measuring (watch must be worn). */
    fun parseLiveHeartRate(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_LIVE_HR) return null
        if (d.size < 4) return emptyList() // menu enter/leave marker, no reading yet
        if (d.u(1) != 0x11 || d.u(2) != 0x00) return null
        val bpm = d.u(3)
        return if (bpm in 1..254) listOf(SensorData.HeartRate(bpm, null, live = true)) else emptyList()
    }

    // ---- HR summary / per-minute pushes (0x18, pushed only — no history request exists) ----

    /**
     * `18 04 YY YY MM DD hh mm <max> <min> <avg>` daily summary and
     * `18 03 YY YY MM DD hh mm <bpm>` per-minute sample, pushed during a measurement.
     * There is NO published LS05-1 history-pull command: the LS02 `18 FA` request and
     * its 12-sample 2-hour blocks (second byte >= 0x07) are NOT parsed here — on LS05-1
     * that layout is unconfirmed, so it returns null instead of inventing readings.
     */
    fun parseHrPush(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_HR_PUSH || d.size < 2) return null
        val sub = d.u(1)
        if (sub == 0x01 || sub == 0x02) return emptyList() // ack of the auto-monitoring command
        if (sub >= 0x07) return null // LS02-only history block layout; not decoded for LS05-1
        return when (sub) {
            0x04 -> {
                if (d.size < 11) return null
                val ts = LsProtocol.timestamp(d.u16(2), d.u(4), d.u(5), d.u(6), d.u(7)) ?: return null
                listOf(SensorData.HeartRateSummary(ts, d.u(8), d.u(9), d.u(10)))
            }
            0x03 -> {
                if (d.size < 9) return null
                val ts = LsProtocol.timestamp(d.u16(2), d.u(4), d.u(5), d.u(6), d.u(7)) ?: return null
                val bpm = d.u(8)
                if (bpm in 1..254) listOf(SensorData.HeartRate(bpm, ts, live = false)) else emptyList()
            }
            else -> null
        }
    }

    // ---- Step history (0x0A) and sleep history (0x1D/0x1E) ----

    /** `0a YY YY MM DD 00 00`: that day's hourly step frames, then `0a fd`. */
    fun buildStepHistoryRequest(date: LocalDate): ByteArray = byteArrayOf(
        CMD_STEP_HISTORY.toByte(),
        (date.year shr 8).toByte(), date.year.toByte(),
        date.monthValue.toByte(), date.dayOfMonth.toByte(), 0x00, 0x00
    )

    fun buildStepHistoryRequest(year: Int, month: Int, day: Int): ByteArray =
        buildStepHistoryRequest(LocalDate.of(year, month, day))

    /**
     * `0a YY YY MM DD hh <total u16> <run start> <run end> ? <run u16> <walk start> <walk end> ? <walk u16>`,
     * one frame per hour (the live-steps layout). A frame that does not fit, or whose total is not
     * run + walk, is kept raw as undecoded. `0a fd` ends the list.
     */
    fun parseStepHistoryFrame(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_STEP_HISTORY || d.size < 2) return null
        if (d.u(1) == 0xFD) return emptyList()
        if (d.size == 18 && d.u(5) in 0..23) {
            val ts = LsProtocol.timestamp(d.u16(1), d.u(3), d.u(4), d.u(5), 0)
            val total = d.u16(6)
            val run = d.u16(11)
            val walk = d.u16(16)
            if (ts != null && total == run + walk) return listOf(SensorData.StepHistory(ts, total, run, walk))
        }
        return listOf(SensorData.UndecodedHistory(SensorData.UndecodedHistory.Kind.STEP_HISTORY, d.toSpacedHex()))
    }

    /** Sleep frames (`1d` header/end, `1e` records), stored raw for SleepDecoder. */
    fun parseSleepFrame(d: ByteArray): List<SensorData>? {
        if (d.size < 1) return null
        val kind = when (d.u(0)) {
            CMD_SLEEP_HEADER -> SensorData.UndecodedHistory.Kind.SLEEP_HEADER
            CMD_SLEEP_RECORD -> SensorData.UndecodedHistory.Kind.SLEEP_RECORD
            else -> return null
        }
        return listOf(SensorData.UndecodedHistory(kind, d.toSpacedHex()))
    }

    /**
     * The secondary channel (6102). GloryFit/UTE watches send sleep records on their second
     * channel, and haylou-ls05 listens on 6002 and 6102, so sleep frames are taken from here too.
     */
    fun parse6102(d: ByteArray): List<SensorData>? = parseSleepFrame(d)

    /** `1d 01`: answered on an LS05-1 with the last night's sleep (see the file header). */
    fun buildSleepHistoryRequest(): ByteArray = byteArrayOf(CMD_SLEEP_HEADER.toByte(), 0x01)

    // ---- Notifications (0x0F) ----

    /**
     * First frame `0f 00 <type> <totalLen> <<=16 B UTF-16BE>`, next frames
     * `0f <seq=1,2…> <<=18 B>`, end `0f fd`. Text truncated to 255 bytes.
     */
    fun buildAlert(type: Int, text: String): List<ByteArray> {
        var bytes = text.toByteArray(Charsets.UTF_16BE)
        if (bytes.size > MAX_NOTIFY_TEXT_BYTES) {
            // Keep a whole number of UTF-16 code units (even byte count).
            bytes = bytes.copyOfRange(0, MAX_NOTIFY_TEXT_BYTES - 1)
        }
        val packets = ArrayList<ByteArray>()
        val first = bytes.copyOfRange(0, minOf(bytes.size, MAX_FIRST_NOTIFY_BYTES))
        packets.add(byteArrayOf(CMD_NOTIFY.toByte(), 0x00, type.toByte(), bytes.size.toByte()) + first)
        var offset = first.size
        var seq = 1
        while (offset < bytes.size) {
            val end = minOf(bytes.size, offset + MAX_NEXT_NOTIFY_BYTES)
            packets.add(byteArrayOf(CMD_NOTIFY.toByte(), seq.toByte()) + bytes.copyOfRange(offset, end))
            offset = end
            seq++
        }
        packets.add(byteArrayOf(CMD_NOTIFY.toByte(), 0xFD.toByte()))
        return packets
    }

    // ---- Weather (0x11, 7-day, 3 frames) ----

    /** Temps are sign-magnitude: bit 7 set = negative. Magnitude is capped at 127. */
    fun encodeTemp(tempC: Int): Byte {
        val mag = minOf(kotlin.math.abs(tempC), 127)
        return (if (tempC < 0) 0x80 or mag else mag).toByte()
    }

    /**
     * Frame 1: `11 01 <code u16 LE> <cur> <high> <low> <pm25 u16 BE> <air u16 BE>
     *          <city 8 B UTF-16BE, max 4 chars>`.
     * Frame 2: `11 02` + 4 x (<code> <high> <low>) for days 2-5.
     * Frame 3: `11 03` + 2 x (<code> <high> <low>) for days 6-7.
     * Ack is `11 0n` per frame.
     */
    fun buildWeather7Day(w: WeatherForecast7Day): List<ByteArray> {
        val cityBytes = ByteArray(8)
        val rawCity = w.city.take(4).toByteArray(Charsets.UTF_16BE)
        rawCity.copyInto(cityBytes, 0, 0, minOf(rawCity.size, 8))
        // Frame 1 layout: [11, 01, codeLE(2), cur, high, low, pm25BE(2), airBE(2), city(8)] = 19 bytes
        val f1 = ByteArray(19)
        f1[0] = CMD_WEATHER.toByte(); f1[1] = 0x01
        f1[2] = (w.type and 0xFF).toByte(); f1[3] = (w.type shr 8).toByte()
        f1[4] = encodeTemp(w.currentTemp); f1[5] = encodeTemp(w.maxTemp); f1[6] = encodeTemp(w.minTemp)
        f1[7] = (w.pm25 shr 8).toByte(); f1[8] = w.pm25.toByte()
        f1[9] = (w.airQuality shr 8).toByte(); f1[10] = w.airQuality.toByte()
        cityBytes.copyInto(f1, 11)
        val day = { i: Int ->
            w.nextDays.getOrNull(i) ?: w.nextDays.lastOrNull() ?: WeatherDay7(w.type, w.maxTemp, w.minTemp)
        }
        val frame2 = ByteArray(14)
        frame2[0] = CMD_WEATHER.toByte(); frame2[1] = 0x02
        for (i in 0 until 4) {
            val d = day(i)
            frame2[2 + i * 3] = d.type.toByte()
            frame2[3 + i * 3] = encodeTemp(d.maxTemp)
            frame2[4 + i * 3] = encodeTemp(d.minTemp)
        }
        val frame3 = ByteArray(8)
        frame3[0] = CMD_WEATHER.toByte(); frame3[1] = 0x03
        for (i in 0 until 2) {
            val d = day(4 + i)
            frame3[2 + i * 3] = d.type.toByte()
            frame3[3 + i * 3] = encodeTemp(d.maxTemp)
            frame3[4 + i * 3] = encodeTemp(d.minTemp)
        }
        return listOf(f1, frame2, frame3)
    }

    // ---- Alarm (0x06, 3 slots) ----

    /** Set: `06 <repeat> <hh> <mm> 02 08 06 00 <slot 1..3>`; repeat is a weekday bitmask (0x7f = every day). */
    fun buildAlarmSet(slot: Int, repeatMask: Int, hour: Int, minute: Int): ByteArray = byteArrayOf(
        CMD_ALARM.toByte(), repeatMask.toByte(), hour.toByte(), minute.toByte(),
        0x02, 0x08, 0x06, 0x00, slot.coerceIn(1, 3).toByte()
    )

    /** Disable: `06 60 00 00 00 00 00 00 <slot>`. Ack is `06 01`. */
    fun buildAlarmDisable(slot: Int): ByteArray = byteArrayOf(
        CMD_ALARM.toByte(), 0x60, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, slot.coerceIn(1, 3).toByte()
    )

    const val ALARM_EVERY_DAY: Int = 0x7F

    /** GUESS: bit0 = Monday ... bit6 = Sunday. Only 0x7F (every day) is confirmed. */
    fun alarmDayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    fun alarmMask(days: Set<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or alarmDayBit(day) }

    fun alarmDays(mask: Int): Set<DayOfWeek> = DayOfWeek.entries.filterTo(LinkedHashSet()) { mask and alarmDayBit(it) != 0 }

    // ---- Find watch (0x06 sub-frame), sedentary reminder (0x14), do not disturb (0x15) ----

    /** Start: `06 00 00 00 01 02 07 01`; stop: `06 00 00 00 00 00 00 00`. Acks are `06 ..`. */
    fun buildFindWatch(start: Boolean): ByteArray =
        if (start) byteArrayOf(CMD_ALARM.toByte(), 0, 0, 0, 0x01, 0x02, 0x07, 0x01)
        else byteArrayOf(CMD_ALARM.toByte(), 0, 0, 0, 0, 0, 0, 0)

    /** `14 <enabled> <intervalMin> 02 05 00 00 <startH> <startM> <endH> <endM> <skipLunch>`. */
    fun buildSedentaryReminder(
        enabled: Boolean, intervalMin: Int, startHour: Int, startMinute: Int,
        endHour: Int, endMinute: Int, skipLunch: Boolean
    ): ByteArray = byteArrayOf(
        CMD_SEDENTARY.toByte(), if (enabled) 0x01 else 0x00, intervalMin.coerceIn(1, 255).toByte(),
        0x02, 0x05, 0x00, 0x00,
        startHour.toByte(), startMinute.toByte(), endHour.toByte(), endMinute.toByte(),
        if (skipLunch) 0x01 else 0x00
    )

    /** `15 00 <startH> <startM> <endH> <endM> <enabled>`. */
    fun buildDoNotDisturb(enabled: Boolean, startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): ByteArray =
        byteArrayOf(
            CMD_DND.toByte(), 0x00,
            startHour.toByte(), startMinute.toByte(), endHour.toByte(), endMinute.toByte(),
            if (enabled) 0x01 else 0x00
        )

    // ---- Watch face (0x1A): query and upload ----

    fun buildWatchFaceQuery(): ByteArray = byteArrayOf(CMD_WATCH_FACE.toByte(), 0x01)

    /** `1a 02`: the watch answers `1a 02 ..` when it is ready for packets on 6101. */
    fun buildWatchFaceUploadStart(): ByteArray = byteArrayOf(CMD_WATCH_FACE.toByte(), 0x02)

    fun buildWatchFaceUploadEnd(): ByteArray = byteArrayOf(CMD_WATCH_FACE.toByte(), 0x03, 0x00)

    /** The watch acknowledges the file in blocks of this many bytes. */
    const val FACE_BLOCK_BYTES: Int = 4096

    /** Packet size assumed when 6101 does not report one. */
    const val DEFAULT_FACE_PACKET_SIZE: Int = 128

    /** Data bytes per 6101 write: the watch's wanted packet size, capped by the link [mtu], minus the 3-byte `1b` packet header. */
    fun watchFacePacketSize(want: Int?, mtu: Int): Int = minOf(want?.takeIf { it > 0 } ?: DEFAULT_FACE_PACKET_SIZE, mtu) - 3

    /** Splits [file] into data parts of at most [payload] bytes that never straddle a [FACE_BLOCK_BYTES] boundary. */
    fun splitWatchFace(file: ByteArray, payload: Int): List<ByteArray> {
        val parts = ArrayList<ByteArray>()
        var blockStart = 0
        while (blockStart < file.size) {
            val blockEnd = minOf(blockStart + FACE_BLOCK_BYTES, file.size)
            var pos = blockStart
            while (pos < blockEnd) {
                val end = minOf(pos + payload, blockEnd)
                parts.add(file.copyOfRange(pos, end))
                pos = end
            }
            blockStart = blockEnd
        }
        return parts
    }

    /** `1b <index u16 BE> <data>`. */
    fun buildWatchFacePacket(index: Int, data: ByteArray): ByteArray =
        byteArrayOf(0x1B, (index shr 8).toByte(), index.toByte()) + data

    /** A 6002 frame of the watch-face command (0x1A, or 0x26 as some firmware answers). */
    fun isWatchFaceReply(d: ByteArray): Boolean =
        d.size >= 2 && (d.u(0) == CMD_WATCH_FACE || d.u(0) == 0x26)

    /** Rough transfer time: a block ack round trip per 4 KiB, a pause every 10 packets and a write per packet. */
    fun estimateWatchFaceUploadMs(sizeBytes: Long, mtu: Int): Long {
        if (sizeBytes <= 0) return 0
        val payload = watchFacePacketSize(null, mtu).coerceAtLeast(1)
        val packets = (sizeBytes + payload - 1) / payload
        val blocks = (sizeBytes + FACE_BLOCK_BYTES - 1) / FACE_BLOCK_BYTES
        return blocks * 150 + packets / 10 * 30 + packets * 8
    }

    /** `1a 01 <plateId u32> <width u16> <height u16> <sType> <maxSize u32>` (15 bytes).
     *  Test watch: 240x240, 1 MiB max. The face file format is not decoded. */
    fun parseWatchFaceInfo(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_WATCH_FACE || d.size < 15 || d.u(1) != 0x01) return null
        return listOf(
            SensorData.WatchFaceInfo(
                plateId = d.u32(2), width = d.u16(6), height = d.u16(8),
                type = d.u(10), maxSizeBytes = d.u32(11)
            )
        )
    }

    // ---- Language (0x25): sent, no visible effect observed yet ----

    fun buildLanguage(languageId: Int): ByteArray =
        byteArrayOf(CMD_LANGUAGE.toByte(), 0xAB.toByte(), languageId.toByte())

    // ---- Music keys from the watch (0x12) ----

    /** `12 07` play/pause, `12 08` next, `12 09` previous, `12 0a [..]` find phone, `12 0d` volume up,
     *  `12 0e` volume down. Find phone carries a state byte (index 3, else 2); 0 stops, absent means start. */
    fun parseMusicKey(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_MUSIC || d.size < 2) return null
        val kind = when (d.u(1)) {
            0x07 -> SensorData.WatchAction.Kind.PLAY_PAUSE
            0x08 -> SensorData.WatchAction.Kind.NEXT
            0x09 -> SensorData.WatchAction.Kind.PREVIOUS
            0x0A -> {
                val state = when {
                    d.size >= 4 -> d.u(3)
                    d.size >= 3 -> d.u(2)
                    else -> 1
                }
                if (state != 0) SensorData.WatchAction.Kind.FIND_PHONE else SensorData.WatchAction.Kind.STOP_FIND_PHONE
            }
            0x0D -> SensorData.WatchAction.Kind.VOLUME_UP
            0x0E -> SensorData.WatchAction.Kind.VOLUME_DOWN
            else -> return null
        }
        return listOf(SensorData.WatchAction(kind))
    }

    /** `0e 02` camera shutter. */
    fun parseCameraKey(d: ByteArray): List<SensorData>? {
        if (d.u(0) != CMD_CAMERA || d.size < 2 || d.u(1) != 0x02) return null
        return listOf(SensorData.WatchAction(SensorData.WatchAction.Kind.CAMERA_SHUTTER))
    }

    // ---- 6002 dispatcher ----

    /**
     * Parse a notification from the LS05-1 command characteristic (6002).
     * Returns null if no parser matched (unknown packet); an empty list if it was
     * recognised but carries no data (ack / echo / subscribe hello).
     */
    fun parse6002(d: ByteArray): List<SensorData>? {
        if (d.isEmpty()) return null
        return when (d.u(0)) {
            CMD_VERSION -> parseVersion(d)
            CMD_BATTERY -> parseBattery(d)
            CMD_SET_TIME -> emptyList() // time-set echo
            CMD_ALARM -> emptyList() // alarm and find-watch acks `06 ..`
            CMD_SEDENTARY, CMD_DND -> emptyList() // acks
            CMD_CAMERA -> parseCameraKey(d)
            CMD_LIVE_STEPS -> parseLiveSteps(d)
            CMD_STEP_HISTORY -> parseStepHistoryFrame(d)
            CMD_NOTIFY -> emptyList() // per-frame ack `0f <seq>`
            CMD_WEATHER -> emptyList() // ack `11 0n`
            CMD_MUSIC -> parseMusicKey(d)
            CMD_LIVE_HR -> parseLiveHeartRate(d)
            CMD_HR_PUSH -> parseHrPush(d)
            CMD_WATCH_FACE -> parseWatchFaceInfo(d)
            CMD_SLEEP_HEADER, CMD_SLEEP_RECORD -> parseSleepFrame(d)
            CMD_BIND -> parseBindReply(d)?.let { listOf(SensorData.BindReply(it)) }
            CMD_LANGUAGE -> emptyList()
            CMD_SUBSCRIBE_HELLO -> emptyList() // `1c` on subscribe
            else -> null
        }
    }
}
