package com.solarsync.app.ble

/**
 * Bookkeeping for the GATT operation queue. Android allows one outstanding GATT operation, so operations run
 * one at a time. Pure (no Android types), so the timeout and late-callback rules are unit tested. Thread-safe.
 *
 * A completion frees the slot only when it belongs to the operation in flight. After the watchdog gives up on
 * an operation and starts the next, a late callback for the old one is ignored instead of letting a third
 * operation start while the second is still in flight.
 */
internal class GattOpQueue<T : Any> {

    /** An operation taken to run, with the token its watchdog uses. */
    class Started<T>(val op: T, val token: Int)

    private val lock = Any()
    private val queue = ArrayDeque<T>()
    private var current: T? = null
    private var token = 0

    fun add(op: T) = synchronized(lock) { queue.addLast(op) }

    /** Takes the next operation if none is in flight; null when busy or empty. */
    fun takeNext(): Started<T>? = synchronized(lock) {
        if (current != null) return null
        val next = queue.removeFirstOrNull() ?: return null
        current = next
        token++
        Started(next, token)
    }

    /** The operation from [takeNext] did not start, so no callback will come: frees the slot. */
    fun notStarted(started: Started<T>) = synchronized(lock) {
        if (token == started.token) current = null
    }

    /** A completion callback. Frees the slot and returns true only if [matches] accepts the operation in flight. */
    fun complete(matches: (T) -> Boolean): Boolean = synchronized(lock) {
        val op = current
        if (op != null && matches(op)) {
            current = null
            true
        } else {
            false
        }
    }

    /** Watchdog: frees the slot if the operation with [token] is still in flight. Returns true if it timed out. */
    fun timeOut(token: Int): Boolean = synchronized(lock) {
        if (current != null && this.token == token) {
            current = null
            true
        } else {
            false
        }
    }

    val isIdle: Boolean get() = synchronized(lock) { current == null && queue.isEmpty() }

    /** Drops every queued operation and forgets the one in flight (the connection was closed). */
    fun clear() = synchronized(lock) {
        queue.clear()
        current = null
        token++
    }
}
