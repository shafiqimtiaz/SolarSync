package com.solarsync.app.viewmodel

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transform

/** Upstream work stops 5 s after the last screen stops collecting, so a rotation does not restart queries. */
val WhileUiSubscribed: SharingStarted = SharingStarted.WhileSubscribed(5_000)

/**
 * Emits the first value at once, then at most one value per [periodMs] (always the latest).
 * Keeps a burst of database changes (live heart-rate readings) from re-running heavy work every time.
 */
fun <T> Flow<T>.throttleLatest(periodMs: Long): Flow<T> = conflate().transform {
    emit(it)
    delay(periodMs)
}

/** Emits [Unit] now and then every [periodMs]. */
fun ticker(periodMs: Long): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(periodMs)
    }
}
