package com.solarsync.app.export

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PagedExportTest {

    private class FakeTable(val rows: List<Long>) {
        val calls = mutableListOf<Long>()
        suspend fun getPage(afterTs: Long, limit: Int): List<Long> {
            calls += afterTs
            return rows.filter { it > afterTs }.take(limit)
        }
    }

    private fun readAll(table: FakeTable, pageSize: Int): List<Long> = runBlocking {
        val seen = mutableListOf<Long>()
        forEachRowInPages(pageSize, { it }, table::getPage) { seen += it }
        seen
    }

    @Test
    fun readsEveryRowInOrderAcrossPages() {
        val table = FakeTable((1L..10L).toList())
        assertEquals((1L..10L).toList(), readAll(table, pageSize = 3))
        assertEquals(listOf(Long.MIN_VALUE, 3L, 6L, 9L), table.calls)
    }

    @Test
    fun anExactlyFullLastPageTakesOneMoreEmptyRead() {
        val table = FakeTable((1L..6L).toList())
        assertEquals((1L..6L).toList(), readAll(table, pageSize = 3))
        assertEquals(listOf(Long.MIN_VALUE, 3L, 6L), table.calls)
    }

    @Test
    fun anEmptyTableWritesNothing() {
        assertEquals(emptyList<Long>(), readAll(FakeTable(emptyList()), pageSize = 3))
    }
}
