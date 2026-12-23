package org.zeravrix.cataloge.rs

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.zeravrix.cataloge.rs.bitmap.Bitmap
import org.zeravrix.cataloge.rs.model.MangaSource
import java.util.concurrent.CopyOnWriteArrayList

internal open class FixtureContext(
    private val reply: (Request) -> String = { error("Unexpected request to ${it.url.host}") },
) : MangaLoaderContext() {
    val requests = CopyOnWriteArrayList<Request>()
    override val cookieJar = CookieJar.NO_COOKIES
    override val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests.add(request)
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(if (request.method == "HEAD" && request.url.encodedPath.endsWith("/2.jpg")) 405 else 200)
            .message("Fixture")
            .header("Content-Type", if (request.url.encodedPath.endsWith(".jpg")) "image/jpeg" else "text/html")
            .body(reply(request).toResponseBody(
                (if (request.url.encodedPath.endsWith(".jpg")) "image/jpeg" else "text/html").toMediaType()
            )).build()
    }.build()

    override fun getConfig(source: MangaSource): org.zeravrix.cataloge.rs.config.MangaSourceConfig = SourceConfigMock()
    override fun getDefaultUserAgent() = "Fixture/1"
    @Deprecated("Provide a base URL")
    override suspend fun evaluateJs(script: String): String = error("No script fixture")
    override suspend fun evaluateJs(baseUrl: String, script: String): String = error("No script fixture")
    override fun redrawImageResponse(response: Response, redraw: (Bitmap) -> Bitmap): Response = error("No bitmap")
    override fun createBitmap(width: Int, height: Int): Bitmap = error("No bitmap")
}
