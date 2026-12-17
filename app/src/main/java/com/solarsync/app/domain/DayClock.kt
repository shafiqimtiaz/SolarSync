package com.solarsync.app.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

const val HOUR_MS = 60L * 60 * 1000
const val DAY_MS = 24 * HOUR_MS

private const val MAX_WAIT_MS = 60_000L
private const val MIN_WAIT_MS = 1_000L
private const val MIDNIGHT_SLACK_MS = 500L

/** An ISO date such as 2026-12-17, or null when [this] isn't one. */
fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

/** Milliseconds from [now] to the start of the next local day (23 or 25 hours long on DST days). */
fun millisUntilNextDay(now: ZonedDateTime): Long =
    Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis()

/** How long to sleep before looking at the date again: until just after midnight, but never more than a minute. */
fun millisUntilNextDateCheck(now: ZonedDateTime): Long =
    (millisUntilNextDay(now) + MIDNIGHT_SLACK_MS).coerceIn(MIN_WAIT_MS, MAX_WAIT_MS)

/**
 * Today's date in the device time zone: emitted when collection starts and again whenever it changes
 * (midnight, or the user changing time zone or clock). The one-minute cap makes it robust against the
 * uptime-based delay pausing while the device sleeps.
 */
fun todayFlow(
    zone: () -> ZoneId = { ZoneId.systemDefault() },
    nowProvider: (ZoneId) -> ZonedDateTime = { ZonedDateTime.now(it) }
): Flow<LocalDate> = flow {
    while (true) {
        val now = nowProvider(zone())
        emit(now.toLocalDate())
        delay(millisUntilNextDateCheck(now))
    }
}.distinctUntilChanged()
