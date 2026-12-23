package org.zeravrix.cataloge.rs.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * Reuse one element for each independent scrolling list. This distinguishes two identical
 * searches on the same parser. Different parser instances are always independent.
 */
public class PaginationSession : AbstractCoroutineContextElement(Key) {
    public companion object Key : CoroutineContext.Key<PaginationSession>
}

public class Paginator internal constructor(
    private val initialPageSize: Int,
    private val clock: () -> Long = System::nanoTime,
) {
    public var firstPage: Int = 1
        @Synchronized get
        @Synchronized set(value) {
            if (field != value) lists.clear()
            field = value
        }

    private data class Key(val request: Any, val session: PaginationSession?)
    private class Cursor(var touched: Long) {
        val next = LinkedHashMap<Int, Int>()
    }

    // A paginator belongs to one parser and one mode (browse/search). Never retain manga or responses.
    private val lists = LinkedHashMap<Key, Cursor>(8, 0.75f, true)

    internal suspend fun <T> load(request: Any, offset: Int, fetch: suspend (Int) -> List<T>): List<T> {
        require(offset >= 0) { "Negative list offset" }
        coroutineContext.ensureActive()
        val key = Key(request, coroutineContext[PaginationSession])
        val (cursor, page) = synchronized(this) {
            val now = clock()
            val iterator = lists.entries.iterator()
            while (iterator.hasNext()) {
                if (now - iterator.next().value.touched < TTL_NANOS) break
                iterator.remove()
            }
            if (offset == 0) lists.remove(key)
            val current = lists.getOrPut(key) { Cursor(now) }
            if (lists.size > MAX_LISTS) lists.remove(lists.keys.first())
            current.touched = now
            val size = initialPageSize.coerceAtLeast(1)
            val fallback = if (offset == 0) firstPage else firstPage + 1 + (offset - 1) / size
            current to (current.next[offset] ?: fallback)
        }
        val result = fetch(page)
        coroutineContext.ensureActive()
        synchronized(this) {
            if (lists[key] !== cursor) throw CancellationException("List refreshed or expired")
            cursor.touched = clock()
            if (result.isNotEmpty()) {
                cursor.next[offset + result.size] = page + 1
                if (cursor.next.size > MAX_OFFSETS) cursor.next.remove(cursor.next.keys.first())
            }
        }
        return result
    }

    private companion object {
        const val MAX_LISTS = 32
        const val MAX_OFFSETS = 64
        const val TTL_NANOS = 15L * 60 * 1_000_000_000
    }
}
