package org.zeravrix.cataloge.rs.util

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.FixtureContext
import org.zeravrix.cataloge.rs.model.MangaParserSource

internal class LinkResolverTest {
    @Test
    fun resolvesKnownHostOffline() = runTest {
        val context = FixtureContext()
        val resolver = context.newLinkResolver("https://www.kumapage.com/book/7")
        assertEquals(MangaParserSource.KUMAPAGE, resolver.getSource())
        assertTrue(context.requests.isEmpty())
    }

    @Test
    fun unknownHostsNeverFetchDetails() = runTest {
        val resolver = FixtureContext().newLinkResolver("https://example.invalid/book/7")
        assertNull(resolver.getSource())
        assertNull(resolver.getManga())
    }
}
