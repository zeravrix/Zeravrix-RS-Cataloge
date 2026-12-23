package org.zeravrix.cataloge.rs

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.zeravrix.cataloge.rs.model.*

internal fun assertDistinctPages(first: List<Manga>, next: List<Manga>) {
    val ids = HashSet<Long>()
    for (item in first + next) assertTrue(ids.add(item.id), "Repeated manga ID ${item.id}")
}

internal class PageValidationTest {
    @Test
    fun acceptsEndButRejectsRepeatedIdentityEvenWithNewTitle() {
        val book = Manga(7L, "Title", emptySet(), "/7", "https://example.invalid/7",
            RATING_UNKNOWN, null, null, emptySet(), null, emptySet(), source = MangaParserSource.KUMAPAGE)
        assertDistinctPages(listOf(book), emptyList())
        assertDistinctPages(listOf(book), listOf(book.copy(id = 8L)))
        assertThrows<AssertionError> { assertDistinctPages(listOf(book), listOf(book.copy(title = "New"))) }
    }
}
