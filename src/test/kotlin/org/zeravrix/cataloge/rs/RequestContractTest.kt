package org.zeravrix.cataloge.rs

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.zeravrix.cataloge.rs.config.*
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.network.UserAgents

internal class RequestContractTest {
    @Test
    fun userAgentDefaultsAndOverrides() {
        val defaults = FixtureContext()
        val configured = object : FixtureContext() {
            override fun getConfig(source: MangaSource): MangaSourceConfig = object : MangaSourceConfig {
                @Suppress("UNCHECKED_CAST")
                override fun <T> get(key: ConfigKey<T>): T =
                    if (key is ConfigKey.UserAgent) "Preferred/2" as T else key.defaultValue
            }
        }
        for (source in listOf(MangaParserSource.DESUME, MangaParserSource.YURIGARDEN)) {
            assertEquals(UserAgents.ZERAVRIX, defaults.newParserInstance(source).getRequestHeaders()["User-Agent"])
            assertEquals("Preferred/2", configured.newParserInstance(source).getRequestHeaders()["User-Agent"])
        }
    }

    @Test
    fun browseEncodesGenreAndRejectsAnInvalidChapterLink() = runTest {
        val source = MangaParserSource.KUMAPAGE
        val tag = MangaTag("A & B+%", "key", source)
        val context = FixtureContext {
            if (it.url.encodedPath == "/daftar-komik") {
                "<div id=daftar-komik><a class='ui link' href='/book/1'><p class=nama-full>Test</p></a></div>"
            } else {
                "<table><tbody id=result-comic><tr><td></td><td>Chapter</td><td></td>" +
                    "<td><a href='#'>Unavailable</a></td></tr></tbody></table>"
            }
        }
        val parser = context.newParserInstance(source)
        val book = parser.getList(0, SortOrder.UPDATED, MangaListFilter(tags = setOf(tag))).single()
        assertEquals(tag.title, context.requests.single().url.queryParameter("genre[]"))
        assertThrows<ParseException> { parser.getDetails(book) }
    }

    @Test
    fun cancelledReaderDoesNotReturnPartialSuccess() = runTest {
        val source = MangaParserSource.MANHWAINDO
        val context = FixtureContext { "<div id=readerarea><img src='/1.jpg'></div>" }
        val parser = context.newParserInstance(source)
        val chapter = MangaChapter(1, null, 1f, 0, "/chapter", null, 0, null, source)
        val job = kotlinx.coroutines.Job()
        job.cancel()
        assertThrows<CancellationException> {
            kotlinx.coroutines.withContext(job) { parser.getPages(chapter) }
        }
        assertTrue(context.requests.isEmpty())
    }
}
