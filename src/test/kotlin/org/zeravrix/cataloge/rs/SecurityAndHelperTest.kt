package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.network.CloudFlareHelper
import org.zeravrix.cataloge.rs.network.OkHttpWebClient
import org.zeravrix.cataloge.rs.util.FaviconParser
import org.zeravrix.cataloge.rs.util.LinkResolver

internal class SecurityAndHelperTest {
    @Test
    fun cloudFlareHelperDetectsChallengeWithinBoundedPeek() {
        val body = "<h2 data-translate=\"blocked_why_headline\">Blocked</h2>" + "x".repeat(512 * 1024)
        val request = Request.Builder().url("https://fixture.invalid/").build()
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(403)
            .message("Forbidden")
            .header("Content-Type", "text/html")
            .body(body.toResponseBody("text/html".toMediaType()))
            .build()
        assertEquals(CloudFlareHelper.PROTECTION_BLOCKED, CloudFlareHelper.checkResponseForProtection(response))
        response.close()
    }

    @Test
    fun faviconParserHandlesManifestWithoutSizesAndProtocolRelativeIcons() = runTest {
        val context = FixtureContext { request ->
            if (request.url.encodedPath == "/manifest.json") {
                """{"icons":[{"src":"//cdn.invalid/logo.png"},{"src":"/app.png","sizes":"192x192"}]}"""
            } else {
                """<link rel="manifest" href="/manifest.json">"""
            }
        }
        val favicons = FaviconParser(OkHttpWebClient(context.httpClient, MangaParserSource.KUMAPAGE), "fixture.invalid")
            .parseFavicons()
        val urls = favicons.map { it.url }.toSet()
        assertEquals(setOf("https://cdn.invalid/logo.png", "https://fixture.invalid/app.png"), urls)
    }

    @Test
    fun linkResolverCachesDomainIndexAndReturnsNullForUnknownHost() = runTest {
        val context = FixtureContext()
        val known = LinkResolver(context, "https://www.kumapage.com/book/7".toHttpUrl()).getSource()
        assertNotNull(known)
        assertEquals(MangaParserSource.KUMAPAGE, known)
        assertNull(LinkResolver(context, "https://unknown-fixture.invalid/book/7".toHttpUrl()).getSource())
    }
}
