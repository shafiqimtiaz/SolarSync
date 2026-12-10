package com.solarsync.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepReplyFilterTest {
    private fun SleepReplyFilter<String>.feed(vararg hex: String) = hex.flatMap { accept(it, it) }

    private val night = arrayOf("1D 01 07 EA 0C 0A 01", "1E 02 34 02 01 00 10", "1D 02")

    @Test fun replyIsHeldUntilItsEnd() {
        val f = SleepReplyFilter<String>()
        assertEquals(emptyList<String>(), f.feed(night[0], night[1]))
        assertEquals(night.toList(), f.feed(night[2]))
    }

    @Test fun repeatedReplyIsDropped() {
        val f = SleepReplyFilter<String>()
        assertEquals(night.toList(), f.feed(*night))
        assertEquals(emptyList<String>(), f.feed(*night))
    }

    @Test fun changedReplyIsStored() {
        val f = SleepReplyFilter<String>()
        f.feed(*night)
        val longer = arrayOf("1D 01 07 EA 0C 0A 02", "1E 02 34 02 01 00 10 03 00 01 01 00 20", "1D 02")
        assertEquals(longer.toList(), f.feed(*longer))
    }

    @Test fun framesOutsideAReplyPassAtOnce() {
        val f = SleepReplyFilter<String>()
        assertEquals(listOf("1E 02 34 02 01 00 10"), f.feed("1E 02 34 02 01 00 10"))
        assertEquals(listOf("1D 02"), f.feed("1D 02"))
    }

    @Test fun newHeaderDropsAnUnfinishedReply() {
        val f = SleepReplyFilter<String>()
        f.feed("1D 01 07 EA 0C 09 02", "1E 01 00 02 01 00 10")
        assertEquals(night.toList(), f.feed(*night))
    }
}
