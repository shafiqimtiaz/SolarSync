package com.solarsync.app.domain

/**
 * True when [minuteOfDay] is inside the window that starts at [startMin] and ends at [endMin] (all minutes after
 * midnight). The window may cross midnight (22:00 to 07:00). The start is inside, the end is outside; equal
 * times make an empty window.
 */
fun isInQuietHours(minuteOfDay: Int, startMin: Int, endMin: Int): Boolean = when {
    startMin == endMin -> false
    startMin < endMin -> minuteOfDay in startMin until endMin
    else -> minuteOfDay >= startMin || minuteOfDay < endMin
}
