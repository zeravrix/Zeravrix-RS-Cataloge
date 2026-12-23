package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.site.id.Kumapage
import org.zeravrix.cataloge.rs.util.generateUid

internal class PilotTest {
    private val card = "<div class='item'><a class='header' href='/book/7'>Alpha</a></div>"
    private fun chapter(source: MangaParserSource) =
        MangaChapter(1L, null, 1f, 0, "/chapter/1", null, 0L, null, source)

    @Test
    fun searchRoundTripsRawFields() = runTest {
        val context = FixtureContext { card }
        val parser = context.newParserInstance(KUMAPAGE)
        for (text in listOf("A & B", "C++", "日本語", "100% + %20")) {
            val tag = MangaTag("Tag", "a&b +%=漫画", KUMAPAGE)
            parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = text, tags = setOf(tag)))
            val body = context.requests.last().body as FormBody
            assertEquals(mapOf("view" to "1", "keyword" to text, "genre" to tag.key),
                (0 until body.size).associate { body.name(it) to body.value(it) })
        }
    }

    @Test
    fun singlePageSearchEndsWithoutAnotherPost() = runTest {
        val context = FixtureContext { card }
        val parser = context.newParserInstance(KUMAPAGE)
        val filter = MangaListFilter(query = "Alpha")
        val first = parser.getList(0, SortOrder.UPDATED, filter)
        assertEquals(1, first.size)
        assertTrue(parser.getList(first.size, SortOrder.UPDATED, filter).isEmpty())
        assertEquals(1, context.requests.size)
        assertEquals(14, Kumapage(context).pageSize)
    }

    @Test
    fun placeholdersDoNotBecomeBlankIds() = runTest {
        val parser = Kumapage(FixtureContext { "<div class=item></div><div class=item><a class=header href=' '></a></div>$card" })
        val result = parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "a")).single()
        assertEquals(parser.generateUid("/book/7"), result.id)
        assertEquals("https://www.kumapage.com/book/7", result.publicUrl)
    }

    @Test
    fun distinguishEmptyAndUnknownLayouts() = runTest {
        suspend fun query(html: String) = Kumapage(FixtureContext { html })
            .getList(0, SortOrder.UPDATED, MangaListFilter(query = "Alpha"))
        assertTrue(query("<div class='no-results'>No results</div>").isEmpty())
        for (html in listOf("<main>Layout changed</main>", "<div class=item>Broken</div>")) {
            assertThrows<ParseException> { query(html) }
        }
    }

    @Test
    fun largeChapterTableKeepsOrderAndIds() = runTest {
        val rows = (300 downTo 1).joinToString("") {
            "<tr><td></td><td>Part $it</td><td>2025-01-01 00:00:00</td><td><a href='/ch/$it'>Read</a></td></tr>"
        }
        val parser = Kumapage(FixtureContext {
            if (it.method == "POST") card else "<table><tbody id=result-comic>$rows</tbody></table>"
        })
        val manga = parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "Alpha")).single()
        val chapters = parser.getDetails(manga).chapters.orEmpty()
        assertEquals((1..300).map { parser.generateUid("/ch/$it") }, chapters.map { it.id })
        assertEquals((1..300).map(Int::toFloat), chapters.map { it.number })
    }

    @Test
    fun refusedHeadDoesNotDropTheMiddlePage() = runTest {
        val context = FixtureContext {
            "<div id=readerarea><img src='/1.jpg'><img data-src='/2.jpg'><img src='/3.jpg'></div>"
        }
        val parser = context.newParserInstance(MANHWAINDO)
        val pages = parser.getPages(chapter(MANHWAINDO))
        assertEquals((1..3).map { "https://manhwaindo.one/$it.jpg" }, pages.map { it.url })
        assertEquals(listOf("GET"), context.requests.map { it.method })
        assertEquals(pages.map { parser.generateUid(it.url) }, pages.map { it.id })
        val request = okhttp3.Request.Builder().url(parser.getPageUrl(pages[1])).build()
        context.httpClient.newCall(request).execute().use { assertTrue(it.isSuccessful) }
    }

    @Test
    fun missingMiddleImageIsAnError() = runTest {
        for ((source, root) in listOf(KUMAPAGE to "class=content_place", MANHWAINDO to "id=readerarea")) {
            val parser = FixtureContext { "<div $root><img src='/1.jpg'><img><img src='/3.jpg'></div>" }
                .newParserInstance(source)
            assertThrows<ParseException> { parser.getPages(chapter(source)) }
        }
    }

    @Test
    fun bothReadersRejectRepeatedOrBlankImageUrls() = runTest {
        for ((source, root) in listOf(KUMAPAGE to "class=content_place", MANHWAINDO to "id=readerarea")) {
            for (contents in listOf("", "<img src='#'>", "<img src='  '>", "<img src='/1.jpg'><img src='/1.jpg'>")) {
                val parser = FixtureContext { "<div $root>$contents</div>" }.newParserInstance(source)
                assertThrows<ParseException> { parser.getPages(chapter(source)) }
            }
        }
    }

    @Test
    fun lazyPageUrlWinsOverPlaceholderAndSizes() = runTest {
        val context = FixtureContext {
            "<div id=readerarea><img data-sizes='auto' src='/1.jpg'>" +
                "<img data-lazy-src='/2.jpg' src='/loading.gif'><img src='/3.jpg'></div>"
        }
        val parser = context.newParserInstance(MANHWAINDO)
        assertEquals((1..3).map { "https://manhwaindo.one/$it.jpg" },
            parser.getPages(chapter(MANHWAINDO)).map { it.url })
        assertEquals(1, context.requests.size)
    }
}
