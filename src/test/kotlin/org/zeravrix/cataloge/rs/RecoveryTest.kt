package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*

internal class RecoveryTest {
    @Test
    fun catalogCardsKeepTheirSourceAndTitle() = runTest {
        val cases = mapOf(
            SPIDERSCANS to "<article><h2><a href='/manga/x/'>Test</a></h2></article>",
            AFRODITSCANS to "<div class=grid><a href='/manga/x'><h3>Test</h3></a></div>",
            HOUSEMANGAS to "<div class=last-mangas-content><div class=image-post><a href='/manga/x' title=Test></a></div></div>",
            KOMIKLOKAL to "<div class=listupd><div class=utao><div class=imgu><a class=series href='/komik/x' title=Test></a></div></div></div>",
            KOMIKID to "<div class=bge><a href='https://komiku.org/manga/x/'><h3>Test</h3></a></div>",
            ACOMICS to "<section class=serial-card><h2 class=title><a href='/x'>Test</a></h2></section>",
            TEMPESTFANSUB to "<div class=postbody><div class=listupd><div class=bs><div class=bsx><a></a></div><div class=bsx><a href='/manga/x/' title=Test></a></div></div></div></div>",
        )
        for ((key, html) in cases) {
            val parser = FixtureContext { html }.newParserInstance(key)
            val item = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
            assertEquals(key, item.source)
            assertEquals("Test", item.title, key.name)
            assertTrue(item.url.isNotBlank())
        }
    }

    @Test
    fun sparseAndCompleteIkenPostsKeepIdentity() = runTest {
        val json = """{"posts":[{"id":42,"slug":"one","postTitle":"One","seriesStatus":"ONGOING","featuredImage":null},
            {"id":43,"slug":"two","postTitle":"Two","seriesStatus":"COMPLETED","author":"A","featuredImage":"cover","postContent":"Text"}]}"""
        for (source in listOf(MANGAGALAXY, VORTEXSCANS)) {
            val items = FixtureContext { json }.newParserInstance(source)
                .getList(0, SortOrder.POPULARITY, MangaListFilter.EMPTY)
            assertEquals(listOf(42L, 43L), items.map { it.id })
            assertNull(items.first().coverUrl)
            assertEquals(setOf("A"), items.last().authors)
            assertEquals("Text", items.last().description)
        }
    }

    @Test
    fun komikLokalUsesArchivePathAndSiblingKeepsQuery() = runTest {
        for (source in listOf(KOMIKLOKAL, SUSHISCAN)) {
            val context = FixtureContext { "<div></div>" }
            context.newParserInstance(source).getList(40, SortOrder.UPDATED, MangaListFilter.EMPTY)
            val url = context.requests.first().url
            if (source == KOMIKLOKAL) {
                assertEquals("/manga/page/2/", url.encodedPath)
                assertNull(url.queryParameter("page"))
            } else assertNotNull(url.queryParameter("page"))
        }
    }

    @Test
    fun anikigaLoadsTheSeriesChapterEndpoint() = runTest {
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/wp-admin/admin-ajax.php" -> "<div class='row c-tabs-item__content'><a href='/manga/x/'></a><div class=post-title>Test</div></div>"
                "/manga/x/" -> "<h1>Test</h1>"
                "/manga/x/ajax/chapters/" -> "<li class=wp-manga-chapter><a href='/chapter/1'>One</a></li>"
                else -> error("Unexpected route")
            }
        }
        val parser = context.newParserInstance(ANIKIGA)
        val item = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        assertEquals(1, parser.getDetails(item).chapters?.size)
    }
}
