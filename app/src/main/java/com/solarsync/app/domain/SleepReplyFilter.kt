package com.solarsync.app.domain

/**
 * LS05-1 sleep frames come as one reply: a `1d 01` header, `1e` records, a `1d 02` end. The app asks
 * on every sync, so the watch sends the same night again and again. A reply is held until its end
 * and let through only if it differs from the last reply let through. Other frames pass at once.
 */
class SleepReplyFilter<T> {
    private val pending = ArrayList<Pair<T, String>>()
    private var lastReply: String? = null

    /** The frames to store now, in order; empty while a reply is open or when it repeats the last one. */
    fun accept(frame: T, hex: String): List<T> {
        val h = hex.trim().uppercase()
        return when {
            h.startsWith("1D 01") -> {
                pending.clear()
                pending += frame to h
                emptyList()
            }
            h.startsWith("1E") && pending.isNotEmpty() -> {
                pending += frame to h
                emptyList()
            }
            h.startsWith("1D 02") && pending.isNotEmpty() -> {
                pending += frame to h
                val reply = pending.joinToString("|") { it.second }
                val out = if (reply == lastReply) emptyList() else pending.map { it.first }
                lastReply = reply
                pending.clear()
                out
            }
            else -> listOf(frame)
        }
    }
}
