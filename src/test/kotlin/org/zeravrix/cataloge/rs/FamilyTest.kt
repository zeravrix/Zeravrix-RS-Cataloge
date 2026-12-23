package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.site.zeistmanga.ZeistMangaParser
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
}
