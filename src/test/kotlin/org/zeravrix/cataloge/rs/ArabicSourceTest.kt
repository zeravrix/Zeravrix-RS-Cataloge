package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.model.MangaParserSource.*
import org.zeravrix.cataloge.rs.util.generateUid

internal class ArabicSourceTest {
    private val query = "عنوان & + #1"

    private suspend fun MangaParser.search() =
        getList(0, SortOrder.UPDATED, MangaListFilter(query = query)).single()

    @Test
    fun swatUsesPublicSeriesAndOrderedCompleteImages() = runTest {
        var count = 2
        var images = """[{"order":2,"image":"https://cdn.invalid/b"},{"order":1,"image":"https://cdn.invalid/a"}]"""
        val ctx = FixtureContext { request ->
            val url = request.url
            assertEquals("appswat.com", url.host)
            when (url.encodedPath.removePrefix("/v2/api/v2")) {
                "/series/" -> {
                    assertEquals(query, url.queryParameter("search"))
                    """{"results":[{"id":7,"title":"Book"}]}"""
                }
                "/series/7/" -> """{"story":"Synopsis"}"""
                "/series/7/chapters/" -> when (url.queryParameter("page")) {
                    "1" -> """{"count":2,"next":"https://other.invalid","results":[{"id":22,"chapter":"2"}]}"""
                    "2" -> """{"count":$count,"next":null,"results":[{"id":11,"chapter":"1"}]}"""
                    else -> error("Unexpected page")
                }
                "/chapters/11/" -> """{"images_count":2,"images":$images}"""
                else -> error("Unexpected route")
            }
        }
        val parser = ctx.newParserInstance(NORMOYUN)
        val item = parser.search()
        assertEquals("https://meshmanga.com/series/7", item.publicUrl)
        val chapters = parser.getDetails(item).chapters.orEmpty()
        assertEquals(listOf(1f, 2f), chapters.map { it.number })
        val pages = parser.getPages(chapters.first())
        assertEquals(listOf("https://cdn.invalid/a", "https://cdn.invalid/b"), pages.map { it.url })
        images = """[{"order":1,"image":"https://cdn.invalid/a"}]"""
        assertTrue(runCatching { parser.getPages(chapters.first()) }.exceptionOrNull() is ParseException)
        images = """[{"order":1,"image":"https://cdn.invalid/a"},{"order":2,"image":"https://cdn.invalid/a"}]"""
        assertTrue(runCatching { parser.getPages(chapters.first()) }.exceptionOrNull() is ParseException)
        count = 3
        assertTrue(runCatching { parser.getDetails(item) }.exceptionOrNull() is ParseException)
    }

    @Test
    fun teamXSearchAndBrowseUseSameIdsAndSkipLockedChapters() = runTest {
        val ctx = FixtureContext {
            when (it.url.encodedPath) {
                "/" -> "<div class=last-chapter><div class=box><a href='/series/x'><h3>X</h3></a></div></div>"
                "/search" -> {
                    assertEquals(query, it.url.queryParameter("keyword"))
                    "<div class=tx-grid><a class=tx-card href='/series/x'><h3 class=tx-card-title>X</h3></a></div>"
                }
                "/series/x" -> """
                    <div class=chapter-card><a class=chapter-link href='/series/x/3'><i class=fa-lock></i></a></div>
                    <div class=chapter-card data-number='2.5'><a class=chapter-link href='/series/x/2.5'></a></div>
                    <div class=chapter-card><a class=chapter-link href='/series/x/1'></a></div>
                """
                "/series/x/1" -> "<div class=image_list><img src='/a.jpg'><img src='/b.jpg'></div>"
                else -> error("Unexpected route")
            }
        }
        val parser = ctx.newParserInstance(TEAMXNOVEL)
        val item = parser.search()
        assertEquals(parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY).single().id, item.id)
        val chapters = parser.getDetails(item).chapters.orEmpty()
        assertEquals(listOf(1f, 2.5f), chapters.map { it.number })
        assertEquals(listOf("/a.jpg", "/b.jpg"), parser.getPages(chapters.first()).map { it.url })
    }

    @Test
    fun teamXContinuesPastLockedChapterBatches() = runTest {
        val ctx = FixtureContext {
            if (it.url.encodedPath == "/search") {
                "<div class=tx-grid><a class=tx-card href='/series/x'><h3>X</h3></a></div>"
            } else {
                val page = it.url.queryParameter("page")?.toInt() ?: 1
                val locked = if (page < 3) "<i class=fa-lock></i>" else ""
                val next = if (page < 3) "<ul class=pagination><li><a href='?page=${page + 1}'>Next</a></li></ul>" else ""
                "<div class=chapter-card><a class=chapter-link href='/series/x/${4 - page}'>$locked</a></div>$next"
            }
        }
        val parser = ctx.newParserInstance(TEAMXNOVEL)
        val result = parser.getDetails(parser.search()).chapters.orEmpty()
        assertEquals("/series/x/1", result.single().url)
    }

    @Test
    fun azoraReopensSavedSeriesAndChecksPageOrder() = runTest {
        var index = 1
        var second = "b.jpg"
        val ctx = FixtureContext {
            when (it.url.encodedPath) {
                "/api/query" -> """{"posts":[{"isNovel":true},{"id":123,"slug":"x","postTitle":"X"}]}"""
                "/api/chapters" -> {
                    assertEquals("123", it.url.queryParameter("postId"))
                    val row = if (it.url.queryParameter("skip") == "0")
                        """{"slug":"chapter-2","isLocked":true,"isAccessible":false}"""
                    else """{"slug":"chapter-1","number":1,"isAccessible":true}"""
                    """{"totalChapterCount":2,"post":{"chapters":[$row]}}"""
                }
                "/series/x/chapter-1" -> """
                    <img src='/logo'>
                    <img src='/a.jpg' data-reader-page-image data-reader-index=0>
                    <img src='/$second' data-reader-page-image data-reader-index=$index>
                """
                else -> error("Unexpected route")
            }
        }
        val saved = ctx.newParserInstance(AZORAMOON).search()
        val parser = ctx.newParserInstance(AZORAMOON)
        assertEquals(parser.generateUid("/series/x"), saved.id)
        val chapter = parser.getDetails(saved).chapters.orEmpty().single()
        assertEquals(2, parser.getPages(chapter).size)
        index = 2
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ParseException)
        index = 1
        second = "a.jpg"
        assertTrue(runCatching { parser.getPages(chapter) }.exceptionOrNull() is ParseException)
    }

    @Test
    fun lekUsesPublicArchiveAndEncodedWordPressSearch() = runTest {
        val ctx = FixtureContext {
            "<div class=page-item-detail><a href='/manga/x'></a><div class=post-title>X</div></div>"
        }
        val parser = ctx.newParserInstance(MANGALEK)
        assertEquals("X", parser.search().title)
        assertEquals("/", ctx.requests.single().url.encodedPath)
        assertEquals(query, ctx.requests.single().url.queryParameter("s"))
        parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals("/", ctx.requests.last().url.encodedPath)
        parser.getList(30, SortOrder.UPDATED, MangaListFilter.EMPTY)
        assertEquals("/page/2/", ctx.requests.last().url.encodedPath)
    }
}
