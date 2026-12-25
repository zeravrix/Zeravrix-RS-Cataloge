package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.site.wpcomics.WpComicsParser
import org.zeravrix.cataloge.rs.site.zeistmanga.ZeistMangaParser
import org.zeravrix.cataloge.rs.util.LinkResolver
import org.zeravrix.cataloge.rs.util.generateUid

internal class FamilyTest {
    @Test
    fun threeSharedReadersPreserveOrder() = runTest {
        val host = "fixture.invalid"
        val urls = (1..3).map { "https://cdn.invalid/$it.jpg" }
        val images = urls.joinToString("") { "<div class=page-break><img data-src='$it'></div>" }
        val context = FixtureContext {
            "<div class=main-col-inner><div id=readerarea class=reading-content>$images</div></div>"
        }
        val readers = listOf(
            object : MadaraParser(context, KUMAPAGE, host) {},
            object : MangaReaderParser(context, MANHWAINDO, host, 20, 10) {},
            object : ZeistMangaParser(context, MANGADEX, host) {},
        )
        for (reader in readers) {
            val chapter = MangaChapter(1, null, 1f, 0, "/chapter", null, 0, null, reader.source)
            val pages = reader.getPages(chapter)
            assertEquals(urls, pages.map { it.url })
            assertEquals(urls.map { reader.generateUid(it) }, pages.map { it.id })
        }
        assertEquals(3, context.requests.size)
    }

    @Test
    fun netTruyenCoversUseImageAttributesAndResolveRelativePaths() = runTest {
        val context = FixtureContext {
            val cards = listOf(
                "<img data-src='/real.jpg' src='https://cdn.invalid/loading.gif'>",
                "<img src='//cdn.invalid/image.jpg'>",
                "<img data-info='https://example.invalid/other'>",
                "",
            ).mapIndexed { index, image ->
                "<div class=item><div class=image><a href='/book/$index'>$image</a></div><h3><a>Book $index</a></h3></div>"
            }
            "<div class=items>${cards.joinToString("")}</div>"
        }
        val parser = context.newParserInstance(NETTRUYENX)
        val books = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals((0..3).map { parser.generateUid(it.toString()) }, books.map { it.id })
        assertEquals(listOf("https://nettruyenx.net/real.jpg", "https://cdn.invalid/image.jpg", null, null),
            books.map { it.coverUrl })
    }

    @Test
    fun netTruyenGlobalSkipsHeadAndRejectsBlankOrDuplicatePages() = runTest {
        val chapter = MangaChapter(1, null, 1f, 0, "/chapter/1", null, 0, null, NETTRUYEN1975)
        val okContext = FixtureContext {
            "<div><div class='page-chapter' id='page_1'><img data-original='/1.jpg'></div>" +
                "<div class='page-chapter' id='page_2'><img data-src='/2.jpg'></div>" +
                "<div class='page-chapter' id='page_3'><img src='/3.jpg'></div></div>"
        }
        val pages = okContext.newParserInstance(NETTRUYEN1975).getPages(chapter)
        assertEquals(listOf("/1.jpg", "/2.jpg", "/3.jpg"), pages.map { it.url })
        assertEquals(listOf("GET"), okContext.requests.map { it.method })

        for (bad in listOf(
            "<div><div class='page-chapter' id='page_2'><img></div></div>",
            "<div><div class='page-chapter' id='page_2'><img src='/1.jpg'></div><div class='page-chapter'><img src='/1.jpg'></div></div>",
        )) {
            val badParser = FixtureContext { bad }.newParserInstance(NETTRUYEN1975)
            assertThrows<ParseException> { badParser.getPages(chapter) }
        }
    }

    @Test
    fun duaLeoTruyenFallsBackAndRejectsBlankOrDuplicatePages() = runTest {
        val chapter = MangaChapter(1, null, 1f, 0, "/chapter/1", null, 0, null, DUALEOTRUYEN)
        val okParser = FixtureContext {
            "<div class='content_view_chap'><img data-original='/1.jpg'><img data-src='/2.jpg'><img src='/3.jpg'></div>"
        }.newParserInstance(DUALEOTRUYEN)
        val pages = okParser.getPages(chapter)
        assertEquals((1..3).map { "https://dualeotruyenev.com/$it.jpg" }, pages.map { it.url })

        for (bad in listOf(
            "<div class='content_view_chap'><img></div>",
            "<div class='content_view_chap'><img src='/1.jpg'><img src='/1.jpg'></div>",
        )) {
            val badParser = FixtureContext { bad }.newParserInstance(DUALEOTRUYEN)
            assertThrows<ParseException> { badParser.getPages(chapter) }
        }
    }

    @Test
    fun wpComicsCoverResolvesRelativePathsAndReturnsNullWhenMissing() = runTest {
        val context = FixtureContext {
            "<div class='items'>" +
                "<div class='item'><div class='image'><a href='/book/1'><img data-src='/rel.jpg'></a></div><h3><a>One</a></h3></div>" +
                "<div class='item'><div class='image'><a href='/book/2'><img data-info='https://other.invalid/x'></a></div><h3><a>Two</a></h3></div>" +
                "</div>"
        }
        val parser = object : WpComicsParser(context, NETTRUYEN, "fixture.invalid") {}
        val books = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals(listOf("https://fixture.invalid/rel.jpg", null), books.map { it.coverUrl })
    }

    @Test
    fun mangaReaderResolveLinkHandlesShortUrl() = runTest {
        val context = FixtureContext()
        val parser = object : MangaReaderParser(context, MANHWAINDO, "fixture.invalid", 20, 10) {}
        val url = "https://fixture.invalid/manga".toHttpUrl()
        assertNull(parser.resolveLink(LinkResolver(context, url), url))
    }
}
