package com.solarsync.app.ble

private const val BASE_BACKOFF_MS = 2_000L
private const val MAX_BACKOFF_MS = 60_000L

/** Wait before reconnect [attempt] (1-based): 2 s, doubling each attempt, capped at 60 s. */
internal fun reconnectDelayMs(attempt: Int): Long =
    minOf(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl minOf(maxOf(attempt, 1) - 1, 10))
