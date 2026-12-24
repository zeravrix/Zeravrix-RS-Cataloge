package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.zeravrix.cataloge.rs.util.src
import org.zeravrix.cataloge.rs.util.requireSrc
import org.json.JSONArray
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser

internal class BatchRecoveryTest {
    @Test
    fun readerSelectsLargestValidDensityWithoutUpsizingCovers() {
        val img = org.jsoup.Jsoup.parse("""<img srcset="/small.webp 1x, /large.webp 2x, /bad.webp NaNx">""",
            "https://fixture.invalid/").selectFirst("img")!!
        assertEquals("https://fixture.invalid/small.webp", img.src())
        assertEquals("https://fixture.invalid/large.webp", img.requireSrc())
    }

    @Test
    fun readerUsesOneCompleteMirrorWithoutCombiningPages() = runTest {
        val context = FixtureContext {
            """<script>ts_reader.run(config);ts_reader.run({"sources":[
                {"images":["partial.png",null]}, {"images":["x","x"]}, {"images":["one","two"]}]});</script>"""
        }
        for (key in listOf(NEKOSCANS, STRAYFANSUB)) {
            val chapter = MangaChapter(7, null, 1f, 0, "/read", null, 0, null, key)
            assertEquals(listOf("one", "two"), context.newParserInstance(key).getPages(chapter).map { it.url })
        }
    }

    @Test
    fun nestedCardsAndUnwrappedPagesKeepRealImageUrls() = runTest {
        for (key in listOf(TECNOPROJECTS, DOMALFANSB)) {
            val context = FixtureContext { request ->
                if (request.url.encodedPath == "/read") {
                    """<div class=reading-content><img class=wp-manga-chapter-img data-sizes=auto
                        data-srcset="/first.png 800w, /other.png 1200w"></div>"""
                } else {
                    """<div class="row c-tabs-item__content">
                        <div class=page-item-detail><a href="#"></a><div class=post-title><a href="/a">A</a></div>
                        <img data-sizes="auto" data-lazy-src="/a.jpg"></div>
                        <div class=page-item-detail><a href="/b"><img alt="B" src="/b.jpg"></a></div>
                        </div>"""
                }
            }
            val parser = context.newParserInstance(key)
            val items = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
            assertEquals(listOf("/a", "/b"), items.map { it.url })
            assertTrue(items.first().coverUrl.orEmpty().endsWith("/a.jpg"))
            val chapter = MangaChapter(7, null, 1f, 0, "/read", null, 0, null, key)
            assertEquals("/other.png", parser.getPages(chapter).single().url)
        }
    }

    @Test
    fun readerBootstrapDoesNotHideHtmlPages() = runTest {
        val context = FixtureContext {
            """<script>var ts_reader = {};</script><div id=readerarea><img data-sizes=auto src="/one.jpg"></div>"""
        }
        val parser = object : MangaReaderParser(context, MANHWAINDO, "fixture.invalid", 20, 10) {}
        val chapter = MangaChapter(7, null, 1f, 0, "/read", null, 0, null, parser.source)
        assertEquals("/one.jpg", parser.getPages(chapter).single().url)
    }

    @Test
    fun chapterQueryKeepsOtherParameters() = runTest {
        val parser = object : org.zeravrix.cataloge.rs.site.madara.MadaraParser(FixtureContext(), TECNOPROJECTS, "fixture.invalid") {
            suspend fun chapters() = getChapters(
                parseMangaList(org.jsoup.Jsoup.parse("""<div class=page-item-detail><a href="/a" title="A"></a></div>""", "https://fixture.invalid/")).single(),
                org.jsoup.Jsoup.parse("""<li class=wp-manga-chapter><a href="/read?v=1&amp;style=paged#p">One</a></li>""", "https://fixture.invalid/")
            )
        }
        assertEquals("/read?v=1&style=list#p", parser.chapters().single().url)
    }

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
