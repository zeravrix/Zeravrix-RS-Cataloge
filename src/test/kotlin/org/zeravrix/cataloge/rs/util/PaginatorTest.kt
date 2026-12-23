package org.zeravrix.cataloge.rs.util

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class PaginatorTest {
    @Test
    fun adaptivePagesAndEmptyEnd() = runTest {
        val paginator = Paginator(12)
        suspend fun load(offset: Int, expected: Int, amount: Int) {
            paginator.load("query", offset) { page ->
                assertEquals(expected, page)
                List(amount) { it }
            }
        }
        load(0, 1, 24)
        load(24, 2, 18)
        load(42, 3, 0)
        load(42, 3, 0)
        load(0, 1, 12)
        load(24, 3, 12)
    }

    @Test
    fun identicalListsHaveSeparateSessionsAndExpire() = runTest {
        var now = 0L
        val paginator = Paginator(10) { now }
        val a = PaginationSession()
        val b = PaginationSession()
        val pages = mutableListOf<Int>()
        suspend fun read(session: PaginationSession, offset: Int, count: Int) = withContext(session) {
            paginator.load("same", offset) { page ->
                pages.add(page)
                List(count) { it }
            }
        }
        read(a, 0, 20)
        read(b, 0, 10)
        read(b, 10, 10)
        read(a, 20, 10)
        read(b, 20, 10)
        now += 16L * 60 * 1_000_000_000
        read(a, 20, 10)
        assertEquals(listOf(1, 1, 2, 2, 3, 3), pages)
    }
}
