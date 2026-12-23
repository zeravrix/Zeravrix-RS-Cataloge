package org.zeravrix.cataloge.rs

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
        assertEquals(4, context.requests.size)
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
