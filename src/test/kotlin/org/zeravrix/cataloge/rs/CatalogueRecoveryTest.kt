package org.zeravrix.cataloge.rs

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*

internal class CatalogueRecoveryTest {
    @Test
    fun nativeReadersNeverHandOffOrFollowUntrustedChapters() = runTest {
        val context = object : FixtureContext({
            when (it.url.encodedPath) {
                "/manga/series/5/" -> throw org.jsoup.HttpStatusException("Forbidden", 403, it.url.toString())
                "/reader/42/name/1" -> "<div id=app></div>"
                "/api/series/42/chapters" -> """{"chapters":[{"chapter":"1.00","releases":[{"id":"74"}]}]}"""
                "/api/chapters/74/unlock/free" -> {
                    assertEquals("POST", it.method)
                    assertEquals("74", it.header("Referer")?.substringAfter("release="))
                    throw org.jsoup.HttpStatusException("Restricted", 409, it.url.toString())
                }
                else -> error("Unexpected request")
            }
        }) {
            override fun requestBrowserAction(parser: MangaParser, url: String): Nothing = error("Unexpected handoff")
        }
        for ((key, path) in listOf(MANGALEK to "/manga/series/5/", DILAR to "/reader/42/name/1")) {
            val parser = context.newParserInstance(key)
            val chapter = MangaChapter(1L, null, 1f, 0, path, null, 0, null, key)
            assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ContentUnavailableException)
            val unsafe = chapter.copy(url = "https://other.invalid$path")
            assertTrue(runCatching { parser.getPages(unsafe) }.exceptionOrNull() is ParseException)
        }
        assertEquals(4, context.requests.size)
    }

    @Test
    fun mangalekCanReadAPublishedChapterWithoutSeriesDetails() = runTest {
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/" -> """<div class=page-item-detail><div class=post-title><a href="/manga/x/">Book</a></div>
                         <div class=chapter-item><a class=btn-link href="/manga/x/5/">5</a></div></div>"""
                "/manga/x/5/" -> """<div class=reading-content><img class=wp-manga-chapter-img data-src="/a.png"></div>"""
                else -> error("Unexpected series request")
            }
        }
        val parser = context.newParserInstance(MANGALEK)
        val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        val pages = parser.getPages(book.chapters.orEmpty().single())
        assertEquals("https://mangaleknet.com/a.png", parser.getPageUrl(pages.single()))
    }

    @Test
    fun ruhMangaCombinesChapterBatchesAndReportsLockedReaders() = runTest {
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/recently-updated/" -> """
                    <div class=uk-panel><h2 class=uk-h5><a href='/manga/x/'>Book</a></h2></div>
                    <h3 class=uk-h5><a href='/manga/sidebar/'>Sidebar</a></h3>
                """
                "/" -> "<article><h2 class=uk-h3><a href='/manga/x/'>Book</a></h2></article>"
                "/manga/x/" -> """
                    <div class=chapter-item><a class=uk-link-toggle href='/manga/x/bolum-2/'><h3>Bölüm 2</h3></a></div>
                    <ul class=uk-pagination><li><a href='/manga/x/bolum/page/2/#chapter-list'>2</a></li></ul>
                """
                "/manga/x/bolum/page/2/" ->
                    "<div class=chapter-item><a class=uk-link-toggle href='/manga/x/bolum-1/'><h3>Bölüm 1</h3></a></div>"
                "/manga/x/bolum-1/" -> "<h3>Kilitli Bölüm</h3>"
                else -> error("Unexpected request")
            }
        }
        val parser = context.newParserInstance(MANGARUHU)
        val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        assertEquals(book.id, parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "Book")).single().id)
        val chapters = parser.getDetails(book).chapters.orEmpty()
        assertEquals(listOf(1f, 2f), chapters.map { it.number })
        assertTrue(runCatching { parser.getPages(chapters.first()) }.exceptionOrNull() is ContentUnavailableException)
    }

    @Test
    fun houseMangasDistinguishesUnavailableChaptersFromMissingMarkup() = runTest {
        var html = "<span class=no-images-disponibles></span>"
        val parser = FixtureContext { html }.newParserInstance(HOUSEMANGAS)
        val chapter = MangaChapter(
            id = 1L, url = "/leer/1", title = null, number = 1f, volume = 0, scanlator = null,
            uploadDate = 0L, branch = null, source = HOUSEMANGAS,
        )
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ContentUnavailableException)
        html = "<div class=image-alls><img src='/1'><img src='/1'></div>"
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ParseException)
    }

    private fun sitemap(vararg paths: String): String = paths.joinToString("", "<urlset>", "</urlset>") {
        "<url><loc>https://dilar.tube$it</loc></url>"
    }

    @Test
    fun dilarPagesSearchAndChapterBoundaries() = runTest {
        val context = FixtureContext {
            assertEquals("dilar.tube", it.url.host)
            when (it.url.encodedPath) {
                "/sitemaps/sitemap-series.xml" -> sitemap(
                    "/series/50/عنوان-تجريبي", "/series/50/عنوان-تجريبي",
                    *(1..30).map { i -> "/series/$i/title-$i" }.toTypedArray()
                )
                "/sitemap.xml" -> """
                    <sitemapindex>
                        <sitemap><loc>https://dilar.tube/sitemaps/sitemap-reader-1.xml</loc></sitemap>
                        <sitemap><loc>https://other.invalid/sitemaps/sitemap-reader-3.xml</loc></sitemap>
                        <sitemap><loc>https://dilar.tube/sitemaps/sitemap-reader-2.xml</loc></sitemap>
                    </sitemapindex>
                """
                "/reader/50/name/1" -> "<div id=app></div>"
                "/api/series/50/chapters" -> """{"chapters":[]}"""
                "/sitemaps/sitemap-reader-2.xml" -> sitemap("/reader/50/name/3", "/reader/51/other/1")
                "/sitemaps/sitemap-reader-1.xml" -> sitemap(
                    "/reader/1/other/7", "/reader/50/name/1", "/reader/50/name/2.5", "/reader/50/name/3"
                )
                else -> error("Unexpected URL")
            }
        }
        val parser = context.newParserInstance(DILAR)
        val list = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals(30, list.size)
        assertEquals("title 30", parser.getList(30, SortOrder.UPDATED, MangaListFilter.EMPTY).single().title)
        val result = parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "عنوان تجريبي")).single()
        assertEquals(list.first().id, result.id)
        assertEquals(1, context.requests.size)
        val chapters = parser.getDetails(result).chapters.orEmpty()
        assertEquals(listOf(1f, 2.5f, 3f), chapters.map { it.number })
        assertEquals(3, chapters.map { it.id }.distinct().size)
        assertTrue(runCatching { parser.getPages(chapters.first()) }.exceptionOrNull() is ContentUnavailableException)
        assertEquals(6, context.requests.size)
    }

    @Test
    fun dilarNormalizesArabicSlugsAndOnlyReadsPublicPages() = runTest {
        var html = """<div id=readerarea><img data-src="/one.png"><img src="/two.png"></div>"""
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/sitemaps/sitemap-series.xml" -> "<urlset><url><loc>https://dilar.tube/series/41/%D8%A3%D9%85%D9%84_جديد/</loc></url></urlset>"
                "/reader/41/book/1" -> html
                else -> error("Unexpected route")
            }
        }
        val parser = context.newParserInstance(DILAR)
        assertEquals("أمل جديد", parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "امل جـديد")).single().title)
        val chapter = MangaChapter(7, null, 1f, 0, "/reader/41/book/1", null, 0, null, DILAR)
        assertEquals(listOf("https://dilar.tube/one.png", "https://dilar.tube/two.png"), parser.getPages(chapter).map { parser.getPageUrl(it) })
        html = """<div id=readerarea><img src="https://other.invalid/one.png"></div>"""
        assertTrue(runCatching { context.newParserInstance(DILAR).getPages(chapter) }.exceptionOrNull() is ContentUnavailableException)
    }

    @Test
    fun dilarRestoresPagesWithoutSavingAccessParameters() = runTest {
        var generation = 0
        val ctx = FixtureContext {
            generation++
            """<div id=readerarea><img src="/page.webp?t=$generation"></div>"""
        }
        val chapter = MangaChapter(12, null, 1f, 0, "/reader/42/book/1", null, 0, null, DILAR)
        val parser = ctx.newParserInstance(DILAR)
        val page = parser.getPages(chapter).single()
        assertFalse(page.url.contains('?'))
        assertEquals("https://dilar.tube/page.webp?t=1", parser.getPageUrl(page))
        val restored = ctx.newParserInstance(DILAR)
        val resolved = List(8) { async { restored.getPageUrl(page) } }.awaitAll()
        assertEquals(setOf("https://dilar.tube/page.webp?t=2"), resolved.toSet())
        assertEquals(page, restored.getPages(chapter).single())
        assertEquals(2, generation)
        for (i in 2..4) restored.getPages(chapter.copy(id = i.toLong(), url = "/reader/42/book/$i"))
        assertEquals("https://dilar.tube/page.webp?t=6", restored.getPageUrl(page))
        assertTrue(runCatching { restored.getPageUrl(page.copy(url = "https://other.invalid/p")) }.isFailure)
        assertEquals(6, generation)
    }

    @Test
    fun mangalekRetainsOnlyAdvertisedChaptersWhenDetailsAreDenied() = runTest {
        val context = FixtureContext {
            if (it.url.encodedPath != "/") throw org.jsoup.HttpStatusException("Forbidden", 403, it.url.toString())
            """<div class=page-item-detail>
                <div class=post-title><a href="/manga/a/">Example</a></div>
                <div class=chapter-item><a class=btn-link href="/manga/a/8/">8</a>
                  <a class=btn-link href="/manga/b/4/">4</a><a class=btn-link href="/manga/a/7/">7</a></div>
            </div>"""
        }
        val parser = context.newParserInstance(MANGALEK)
        val item = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        val details = parser.getDetails(item)
        assertEquals(listOf(7f, 8f), details.chapters.orEmpty().map { it.number })
        assertEquals(details.chapters, parser.getDetails(item.copy(chapters = null)).chapters)
        val saved = listOf(details.chapters!!.first().copy(id = 1, number = 1f)) + details.chapters.orEmpty()
        assertEquals(saved, parser.getDetails(item.copy(chapters = saved)).chapters)
        assertEquals(item.id, parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "Exam")).single().id)
        assertEquals(2, context.requests.size)
    }

    @Test
    fun dilarRejectsApplicationShellAsCatalogue() = runTest {
        val parser = FixtureContext { "<html><body><div id=app></div></body></html>" }.newParserInstance(DILAR)
        val run = runCatching { parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY) }
        assertTrue(run.exceptionOrNull() is ParseException)
    }

    @Test
    fun arabicArchivesRespectTheirOwnHostAndSize() = runTest {
        for ((key, host, size) in listOf(
            Triple(MANGALEK, "mangaleknet.com", 30), Triple(MANGARBIC, "mangaleknet.com", 30),
            Triple(MANGASPARK, "sparkmanga.net", 20)
        )) {
            val context = FixtureContext {
                assertEquals(host, it.url.host)
                """
                    <div class=page-item-detail>
                        <div class=item-thumb><a href='/ad/'><img src='/cover.png'></a></div>
                        <div class=post-title><a href='/manga/x/'>Book</a></div><span class=score>4.5</span>
                        <a href='/manga/x/22/'>22</a>
                    </div>
                    <div class=page-item-detail><div class=post-title><a href='/manga/x/'>Book</a></div></div>
                """
            }
            val parser = context.newParserInstance(key)
            val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
            assertEquals(key, book.source)
            assertEquals("/manga/x/", book.url)
            assertEquals("https://$host/cover.png", book.coverUrl)
            assertEquals(0.9f, book.rating)
            parser.getList(size, SortOrder.UPDATED, MangaListFilter.EMPTY)
            assertEquals("/page/2/", context.requests.last().url.encodedPath)
            parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "عنوان & +"))
            assertEquals(setOf("s"), context.requests.last().url.queryParameterNames)
            assertEquals("عنوان & +", context.requests.last().url.queryParameter("s"))
        }
    }

    @Test
    fun drakeUsesAllPublicPanelsAndRejectsPartialReaders() = runTest {
        var count = 4
        var restricted = false
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/series" -> """
                    <div class=card-feedback><a href='/series/comic/x?ref=browse'><h3>Book</h3></a></div>
                    <div class=card-feedback><a href='/series/novel/x'><h3>Novel</h3></a></div>
                """
                "/series/comic/x" -> """
                    <a href='/series/comic/x/chapter/1'>Start Reading</a>
                    <a href='/series/comic/x/chapter/1'>Chapter 1</a>
                    <div class='group/row'><span class=lucide-lock></span>
                        <a href='/series/comic/x/chapter/2'>Chapter 2</a></div>
                """
                "/series/comic/x/chapter/1" -> {
                    val rows = JSONArray()
                    for (n in 1..count) rows.put(JSONObject().put("kind", "CONTENT").put("pageNumber", n)
                        .put("imageUrl", "/uploads/series/x/$n.jpg").put("isRedacted", restricted).put("isEncrypted", false))
                    val data = JSONObject().put("pages", rows).toString()
                    val parts = data.chunked(70).joinToString("") { part ->
                        "<script>self.__next_f.push(${JSONArray().put(1).put(part)})</script>"
                    }
                    val panels = (1..4).joinToString("") { n -> "<div data-page-number=$n></div>" }
                    "<div data-reader-stack>$panels</div>$parts"
                }
                else -> error("Unexpected URL")
            }
        }
        val parser = context.newParserInstance(DRAKESCANS)
        val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        assertEquals("/series/comic/x", book.url)
        val chapter = parser.getDetails(book).chapters.orEmpty().single()
        assertEquals(4, parser.getPages(chapter).size)
        restricted = true
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ContentUnavailableException)
        count = 3
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ParseException)
    }
}
