package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*

internal class RecoveryTest {
    @Test
    fun luaUsesOnePublicFeedAndOnlyFreeChaptersOfTheRequestedSeries() = runTest {
        val ctx = FixtureContext {
            when (it.url.encodedPath) {
                "/" -> """
                    <div><a class=block><img src='/cover.jpg'></a><div>
                        <a class=text-xs href='/series/x'>Example</a>
                        <a class=text-xs href='/series/x'>Example</a>
                        <a class=text-xs href='/series/y'>Another</a>
                    </div></div>
                """
                "/series/x" -> """
                    <ul>
                        <li><a href='/series/x/chapter-3'><span>Chapter 3</span><span>100</span></a></li>
                        <li><a href='/series/y/chapter-3'><span>Chapter 3</span><span>Free</span></a></li>
                        <li><a href='/series/x/chapter-2'><span>Chapter 2</span><span>Free</span></a></li>
                        <li><a href='/series/x/chapter-1'><span>Chapter 1</span><span>Free</span></a></li>
                    </ul>
                """
                "/series/x/chapter-1" -> """
                    <img src='/logo.png'><img data-comic-page=true src='/a.jpg'><img data-comic-page=true src='/b.jpg'>
                """
                else -> error("Unexpected route")
            }
        }
        val parser = ctx.newParserInstance(LUASCANS)
        val titles = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals(2, titles.size)
        assertTrue(parser.getList(2, SortOrder.UPDATED, MangaListFilter.EMPTY).isEmpty())
        assertEquals(1, ctx.requests.size)
        val result = parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = "EXAM")).single()
        assertEquals(titles.first().id, result.id)
        val chapters = parser.getDetails(result).chapters.orEmpty()
        assertEquals(listOf(1f, 2f), chapters.map { it.number })
        assertEquals(listOf("/a.jpg", "/b.jpg"), parser.getPages(chapters.first()).map { it.url })
    }

    @Test
    fun onmaRoutesSearchToFilterListAndKeepsLatestFeed() = runTest {
        val query = "كتاب & title"
        val ctx = FixtureContext {
            when (it.url.encodedPath) {
                "/latest-release" -> "<div class=manga-item><h3><a href='/manga/x'>X</a></h3></div>"
                "/filterList/" -> {
                    assertEquals(query, it.url.queryParameter("alpha"))
                    assertEquals("views", it.url.queryParameter("sortBy"))
                    "<div class=chapter-container><a href='/manga/x'></a><h5 class=media-heading>X</h5><span>4</span></div>"
                }
                else -> error("Unexpected route")
            }
        }
        val parser = ctx.newParserInstance(ONMA)
        val first = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        val searched = parser.getList(0, SortOrder.UPDATED, MangaListFilter(query = query)).single()
        assertEquals(first.id, searched.id)
    }


    @Test
    fun ikenSkipsInaccessibleChaptersAndPreservesOlderFeeds() = runTest {
        val context = FixtureContext {
            when (it.url.encodedPath) {
                "/api/query" -> """{"posts":[{"id":1,"slug":"book","postTitle":"X","seriesStatus":"ONGOING"}]}"""
                "/api/chapters" -> """{"post":{"slug":"book","chapters":[
                    {"isLocked":true},{"isAccessible":false},
                    {"id":2,"slug":"two","createdAt":"2025-01-02","isAccessible":true},
                    {"id":1,"slug":"one","createdAt":"2025-01-01"}]}}"""
                else -> error("Unexpected route")
            }
        }
        val parser = context.newParserInstance(MANGAGALAXY)
        val manga = parser.getList(0, SortOrder.POPULARITY, MangaListFilter.EMPTY).single()
        assertEquals(listOf(1L, 2L), parser.getDetails(manga).chapters.orEmpty().map { it.id })
    }

    @Test
    fun manganatoLoadsAllChapterBatchesAndIgnoresCarousel() = runTest {
        var repeated = false
        val context = FixtureContext {
            assertEquals("www.manganato.gg", it.url.host)
            when (it.url.encodedPath) {
                "/genre/all" -> "<div class=list-comic-item-wrap><h3><a href='/manga/x'>Book</a></h3></div>"
                "/manga/x" -> "<a href='/other/chapter-1'>Other</a><div id=chapter-list-container data-comic-slug=x></div>"
                "/api/manga/x/chapters" -> {
                    val offset = it.url.queryParameter("offset")!!.toInt()
                    val number = if (repeated) 2 else 2 - offset
                    """{"data":{"pagination":{"offset":$offset,"total":2,"has_more":${offset == 0}},
                        "chapters":[{"chapter_slug":"chapter-$number","chapter_num":$number}]}}"""
                }
                "/manga/x/chapter-1" -> "<div class=container-chapter-reader><img src='/page.jpg'></div>"
                else -> error("Unexpected route")
            }
        }
        val parser = context.newParserInstance(MANGANATO)
        val manga = parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single()
        val chapters = parser.getDetails(manga).chapters.orEmpty()
        assertEquals(listOf(1f, 2f), chapters.map { it.number })
        assertEquals("/page.jpg", parser.getPages(chapters.first()).single().url)
        repeated = true
        assertTrue(runCatching { parser.getDetails(manga) }.exceptionOrNull() is ParseException)
    }

    @Test
    fun acomicsReportsAgeRestrictionBeforeParsingPages() = runTest {
        val context = FixtureContext { "<section class='serial-age-restriction'></section>" }
        val parser = context.newParserInstance(ACOMICS)
        val page = MangaPage(id = 1L, url = "https://acomics.ru/test/1", preview = null, source = ACOMICS)
        assertTrue(runCatching { parser.getPageUrl(page) }.exceptionOrNull() is ContentUnavailableException)
        assertEquals(1, context.requests.size)
        assertNull(context.requests.single().header("Cookie"))
    }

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
