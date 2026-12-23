@file:Suppress("DEPRECATION")
package org.zeravrix.cataloge.rs

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.FlexiblePagedMangaParser
import org.zeravrix.cataloge.rs.core.MangaParserWrapper
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.search.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser

internal class PagingContractTest {
    private val a = MangaListFilter(query = "A")
    private val b = MangaListFilter(query = "B")

    private class Probe(first: Int) :
        MadaraParser(FixtureContext(), MangaParserSource.KUMAPAGE, "fixture.invalid", 12) {
        init { setFirstPage(first) }
        val pages = mutableListOf<Int>()
        var count = 20
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
            pages.add(page)
            val size = count
            gate?.await()
            return List(size) {
                Manga(it.toLong(), "Title", emptySet(), "/$it", "https://fixture.invalid/$it",
                    RATING_UNKNOWN, null, null, emptySet(), null, emptySet(), source = source)
            }
        }
    }

    @Test
    fun interleavedQueriesAndOrders() = runTest {
        for (first in 0..1) {
            for ((other, order) in listOf(b to SortOrder.UPDATED, a to SortOrder.NEWEST,
                a.copy(year = 2022) to SortOrder.UPDATED)) {
                val parser = Probe(first)
                parser.getList(0, SortOrder.UPDATED, a)
                parser.count = 10
                parser.getList(0, order, other)
                parser.getList(10, order, other)
                parser.getList(20, SortOrder.UPDATED, a)
                parser.getList(20, order, other)
                assertEquals(listOf(first, first, first+1, first+1, first+2), parser.pages)
            }
        }
    }

    @Test
    fun lateResponseAfterRefreshCannotChangeTheNextPage() = runTest {
        val parser = Probe(1)
        parser.count = 10
        parser.getList(0, SortOrder.UPDATED, a)
        val gate = CompletableDeferred<Unit>()
        parser.gate = gate
        val old = async(start = CoroutineStart.UNDISPATCHED) { parser.getList(10, SortOrder.UPDATED, a) }
        parser.gate = null
        parser.count = 20
        parser.getList(0, SortOrder.UPDATED, a)
        gate.complete(Unit)
        old.join()
        parser.getList(20, SortOrder.UPDATED, a)
        assertEquals(2, parser.pages.last())
        assertTrue(old.isCancelled)
    }

    @Test
    fun wrapperExposesAuthProvider() = runTest {
        val parser = Probe(1)
        val provider = requireNotNull(MangaParserWrapper(parser).authorizationProvider)
        assertSame(parser, provider)
        assertFalse(provider.isAuthorized())
    }

    @Test
    fun differentBrowseAndSearchSettings() = runTest {
        val pages = mutableListOf<Int>()
        val parser = object : FlexiblePagedMangaParser(FixtureContext(), MangaParserSource.KUMAPAGE, 20, 5) {
            init { setFirstPage(0, 1) }
            override val availableSortOrders = setOf(SortOrder.UPDATED)
            override val configKeyDomain = ConfigKey.Domain("fixture.invalid")
            override val searchQueryCapabilities = MangaSearchQueryCapabilities()
            override suspend fun getFilterOptions() = MangaListFilterOptions()
            override suspend fun getDetails(manga: Manga) = manga
            override suspend fun getPages(chapter: MangaChapter) = emptyList<MangaPage>()
            override suspend fun getListPage(query: MangaSearchQuery, page: Int): List<Manga> {
                pages.add(page)
                return emptyList()
            }
        }
        val title = QueryCriteria.Match(SearchableField.TITLE_NAME, "A")
        for (offset in listOf(0, 20)) {
            parser.getList(MangaSearchQuery.Builder().offset(offset).build())
            parser.getList(MangaSearchQuery.Builder().criterion(title).offset(offset).build())
        }
        assertEquals(listOf(0, 1, 1, 5), pages)
    }
}
