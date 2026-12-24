package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser

internal class BatchRecoveryTest {
    @Test
    fun archivesRejectingPostUsePagedGet() = runTest {
        for (key in listOf(TECNOPROJECTS, DOMALFANSB, MANGASORIGINESUNOFFICIAL, PSUNICORN)) {
            val context = FixtureContext { "<div class=page-item-detail><a href='/manga/a/'></a><div class=post-title>A</div></div>" }
            val parser = context.newParserInstance(key)
            val query = MangaListFilter(query = "A & +")
            assertEquals(key, parser.getList(0, SortOrder.UPDATED, query).single().source)
            parser.getList(1, SortOrder.UPDATED, query)
            assertEquals(listOf("/", "/page/2/"), context.requests.map { it.url.encodedPath })
            for (request in context.requests) {
                assertEquals("GET", request.method)
                assertEquals(query.query, request.url.queryParameter("s"))
            }
        }
    }

    @Test
    fun readerFindsTheActualCallAndRejectsGaps() = runTest {
        var images = """["one.jpg","two.jpg"]"""
        val context = FixtureContext {
            """<script>var ts_reader = {};</script>
                <script>init();ts_reader.run({"sources":[{"images":[]},{"images":$images}]});after();</script>"""
        }
        val parser = object : MangaReaderParser(context, MANHWAINDO, "fixture.invalid", 20, 10) {}
        val chapter = MangaChapter(7, null, 1f, 0, "/read", null, 0, null, parser.source)
        assertEquals(listOf("one.jpg", "two.jpg"), parser.getPages(chapter).map { it.url })
        images = """["one.jpg",null,"two.jpg"]"""
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ParseException)
    }

    @Test
    fun ikenFollowsRawOffsetsAndReadsChunkedImageLists() = runTest {
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/api/query" -> """{"posts":[{"id":3,"slug":"x","postTitle":"X","seriesStatus":"ONGOING"}]}"""
                "/api/chapters" -> {
                    val row = when (it.url.queryParameter("skip")) {
                        "0" -> """{"isLocked":true}"""
                        "1" -> """{"id":8,"slug":"one","number":1}"""
                        else -> error("Wrong offset")
                    }
                    """{"totalChapterCount":2,"post":{"chapters":[$row]}}"""
                }
                "/series/x/one" -> {
                    val text = """{"images":[{"url":"https://cdn.invalid/a]b"},{"url":"https://cdn.invalid/c"}]}"""
                    "<script>var imagesLoaded = []</script>" + text.chunked(17).joinToString("") { part ->
                        "<script>self.__next_f.push(${JSONArray().put(1).put(part)})</script>"
                    }
                }
                else -> error("Unexpected route")
            }
        }
        for (key in listOf(MANGAGALAXY, VORTEXSCANS, HIVECOMIC, MAGUSMANGA)) {
            val parser = context.newParserInstance(key)
            val book = parser.getList(0, SortOrder.POPULARITY, MangaListFilter.EMPTY).single()
            val chapter = parser.getDetails(book).chapters.orEmpty().single()
            assertEquals("/series/x/one", chapter.url)
            assertEquals(listOf("https://cdn.invalid/a]b", "https://cdn.invalid/c"), parser.getPages(chapter).map { it.url })
        }
    }

    @Test
    fun rizzAcceptsWrappedSearchDataAndReusesTheSlugPrefix() = runTest {
        val context = FixtureContext {
            if (it.url.encodedPath == "/series") {
                "<div class=listupd><div class=bs><div class=bsx><a href='/series/r42-first'>First</a></div></div></div>"
            } else """{"data":[{"id":7,"title":"Second Book!"}]}"""
        }
        val parser = context.newParserInstance(RIZZCOMIC)
        val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        assertEquals("/series/r42-second-book", book.url)
        assertNull(book.coverUrl)
        assertEquals(RATING_UNKNOWN, book.rating)
    }
}
