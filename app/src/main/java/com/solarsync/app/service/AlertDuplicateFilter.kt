package com.solarsync.app.service

/**
 * Remembers recently seen alert keys so the same notification (apps often post it twice, or update it
 * repeatedly) is only forwarded once per [windowMs]. Bounded: at most [capacity] keys are kept.
 */
class AlertDuplicateFilter(private val windowMs: Long = 5_000L, private val capacity: Int = 32) {

    private val seen = LinkedHashMap<String, Long>()

    /** True if [key] was already accepted within the window; otherwise records it and returns false. */
    @Synchronized
    fun isDuplicate(key: String, nowMs: Long): Boolean {
        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            if (nowMs - iterator.next().value >= windowMs) iterator.remove() else break // oldest first
        }
        val last = seen[key]
        if (last != null && nowMs - last < windowMs) return true
        seen.remove(key)
        seen[key] = nowMs
        while (seen.size > capacity) seen.remove(seen.keys.first())
        return false
    }
}
