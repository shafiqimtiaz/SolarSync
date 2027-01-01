package com.solarsync.app.domain

/** What a navigation notification says about the next turn: [distance] as the phone shows it, if it does, and [what] to do there. */
data class NextTurn(val distance: String?, val meters: Double?, val what: String) {
    val alert get() = if (distance == null) "Next: $what" else "In $distance: $what"
}

/** What was last read from Google Maps and done with it, for the user to check; [fields] is the notification as it came. */
data class MapsStatus(val result: String, val fields: String, val lastSent: String? = null)

const val MAPS_PACKAGE = "com.google.android.apps.maps"

private val DISTANCE = Regex("""(\d+(?:[.,]\d+)*)\s*(km|mi|ft|yd|m)\b""")
private val HARD_SPACE = Regex("[\\u00A0\\u202F]")
private val TOWARD = Regex("""^towards?\b""", RegexOption.IGNORE_CASE)
private val SIDE_WORD = Regex("""\b(left|right)\b""", RegexOption.IGNORE_CASE)

/**
 * Reads the next turn from a notification's [title], which holds the distance, its [text], usually only the street,
 * and the [side] its arrow points to. Android's Live Updates may leave those empty and give the distance in the
 * status bar [chip], or not at all. On a straight stretch Maps says only "toward Oak Rd". [navigating] is true when
 * the notification is marked as navigation. Null without anything to say about the turn.
 */
fun nextTurn(title: String, text: String, side: String?, chip: String = "", navigating: Boolean = false): NextTurn? {
    val plain = listOf(title, chip).map { it.replace(HARD_SPACE, " ") }.let { all -> all.firstOrNull(DISTANCE::containsMatchIn) ?: all[0] }
    val match = DISTANCE.find(plain)
    if (match == null) {
        // Maps has other lasting notifications, such as location sharing; they are not directions.
        val words = listOf(plain, text.trim()).filter { it.isNotBlank() }
        val told = words.any(SIDE_WORD::containsMatchIn)
        val directions = side != null || told || words.any(TOWARD::containsMatchIn) || navigating && words.isNotEmpty()
        return if (!directions) null else NextTurn(null, null, (listOfNotNull(side.takeIf { !told }) + words).joinToString(", "))
    }
    val number = match.groupValues[1].replace(Regex(""",(?=\d{3}$)"""), "").replace(',', '.').toDoubleOrNull() ?: return null
    val perUnit = when (match.groupValues[2]) {
        "km" -> 1000.0
        "mi" -> 1609.344
        "ft" -> 0.3048
        "yd" -> 0.9144
        else -> 1.0
    }
    val rest = plain.removeRange(match.range).trim { !it.isLetterOrDigit() }
    val words = listOf(rest, text.trim()).filter { it.isNotEmpty() }
    val turn = side?.takeIf { words.none(SIDE_WORD::containsMatchIn) }
    val what = (listOfNotNull(turn) + words).joinToString(", ")
    return if (what.isEmpty()) null else NextTurn(match.value, number * perUnit, what)
}

/**
 * Picks the moments to announce a turn: once about [LEAD_S] seconds before it at the current speed, and the first one
 * also when navigation starts. Without distances, each left or right is announced when it first shows; going straight
 * only when navigation starts.
 */
class TurnTimer {
    private var what: String? = null
    private var nearest = 0.0
    private var announced = false
    private var speed: Double? = null

    /** When the shown distance last changed, and to what. The distance is rounded, so only changes tell the speed. */
    private val changes = ArrayDeque<Pair<Long, Double>>()
    private var shown = 0.0

    /** Navigation ended: the next turn starts a new one. */
    fun reset() {
        what = null
    }

    /** True when [turn], as shown at [nowMs], should be announced now. */
    fun isDue(turn: NextTurn, nowMs: Long): Boolean {
        val starting = what == null
        if (turn.meters == null) {
            if (!starting && !SIDE_WORD.containsMatchIn(turn.what)) return false
            return (turn.what != what).also { what = turn.what }
        }
        // The same words with a much longer distance are the next turn, not a rounding step.
        if (turn.what != what || turn.meters > nearest * 2 + 30) {
            what = turn.what
            nearest = turn.meters
            shown = turn.meters
            announced = false
            changes.clear()
        } else if (turn.meters != shown) {
            shown = turn.meters
            nearest = minOf(nearest, shown)
            changes += nowMs to shown
            while (nowMs - changes.first().first > SPEED_WINDOW_MS) changes.removeFirst()
            val (since, from) = changes.first()
            if (nowMs - since >= MIN_SPEED_SPAN_MS) speed = (from - shown).coerceAtLeast(0.0) * 1000 / (nowMs - since)
        }
        val lead = speed?.let { (it * LEAD_S).coerceIn(MIN_LEAD_M, MAX_LEAD_M) } ?: DEFAULT_LEAD_M
        if (announced || turn.meters > lead) return starting
        announced = true
        return true
    }

    private companion object {
        const val LEAD_S = 15
        const val MIN_LEAD_M = 25.0
        const val MAX_LEAD_M = 500.0
        const val DEFAULT_LEAD_M = 50.0
        const val SPEED_WINDOW_MS = 30_000L
        const val MIN_SPEED_SPAN_MS = 3_000L
    }
}

/**
 * "Left" or "Right" for an arrow drawn in [pixels] (ARGB, [width] wide), from where its upper part sits compared
 * to its foot; null when it is not clearly to one side, as for straight on.
 */
fun arrowSide(pixels: IntArray, width: Int): String? {
    val ink = pixels.indices.filter { pixels[it] ushr 24 > 127 }
    if (ink.isEmpty()) return null
    val top = ink.first() / width
    val tall = ink.last() / width - top + 1
    val wide = ink.maxOf { it % width } - ink.minOf { it % width } + 1
    val head = ink.filter { it / width < top + tall * 0.6 }.map { it % width }.average()
    val foot = ink.filter { it / width >= top + tall * 0.85 }.map { it % width }.average()
    val lean = (head - foot) / wide
    return if (lean < -MIN_LEAN) "Left" else if (lean > MIN_LEAN) "Right" else null
}

private const val MIN_LEAN = 0.12
