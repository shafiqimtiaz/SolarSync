package com.solarsync.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The "24-hour time" setting, provided at the root of the UI. */
val LocalIs24Hour = compositionLocalOf { true }

private val CLOCK_24 = DateTimeFormatter.ofPattern("HH:mm")
private val CLOCK_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val CLOCK_SECONDS_24 = DateTimeFormatter.ofPattern("HH:mm:ss")
private val CLOCK_SECONDS_12 = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.ENGLISH)

@Composable
fun clockFormat(): DateTimeFormatter = if (LocalIs24Hour.current) CLOCK_24 else CLOCK_12

@Composable
fun clockSecondsFormat(): DateTimeFormatter = if (LocalIs24Hour.current) CLOCK_SECONDS_24 else CLOCK_SECONDS_12

/** Short hour label for chart axes: "09" in 24-hour time, "9a" / "12p" in 12-hour time. */
fun hourLabel(hour: Int, is24h: Boolean): String {
    if (is24h) return String.format(Locale.US, "%02d", hour)
    val h = hour % 12
    return "${if (h == 0) 12 else h}${if (hour < 12) "a" else "p"}"
}
