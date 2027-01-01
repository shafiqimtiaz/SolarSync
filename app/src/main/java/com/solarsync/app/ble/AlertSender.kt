package com.solarsync.app.ble

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sends LS05-1 alerts one at a time, each frame only once the watch has confirmed the one before. Frames sent all
 * at once were stored without lighting the screen. The watch doesn't buzz for an alert, so [buzz] does, once it has
 * all of it.
 */
class AlertSender(private val timeoutMs: Long = 1_000, private val buzzMs: Long = 1_000, private val buzz: (on: Boolean) -> Unit) {
    private val acks = MutableSharedFlow<Byte>(extraBufferCapacity = 32)
    private val sending = Mutex()

    /** False when [write] could not send, as when the watch is gone. A missing confirmation only costs the wait. */
    suspend fun send(frames: List<ByteArray>, write: (ByteArray) -> Boolean): Boolean = sending.withLock {
        for (frame in frames) {
            var written = false
            withTimeoutOrNull(timeoutMs) {
                // Listen before writing so a fast confirmation is not missed.
                acks.onSubscription {
                    written = write(frame)
                    if (!written) emit(frame[1])
                }.first { it == frame[1] }
            }
            if (!written) return false
        }
        try {
            buzz(true)
            delay(buzzMs)
        } finally {
            buzz(false)
        }
        true
    }

    /** The watch confirms an alert frame by repeating its first two bytes. */
    fun onFrame(frame: ByteArray) {
        if (frame.size >= 2 && frame[0].toInt() == Ls05Protocol.CMD_NOTIFY) acks.tryEmit(frame[1])
    }
}
