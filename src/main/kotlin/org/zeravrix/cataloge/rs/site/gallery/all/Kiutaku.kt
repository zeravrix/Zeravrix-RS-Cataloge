package org.zeravrix.cataloge.rs.site.gallery.all

import okhttp3.Interceptor
import okhttp3.Response
import org.zeravrix.cataloge.rs.*
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.gallery.GalleryParser

@MangaSourceParser("KIUTAKU", "Kiutaku", type = ContentType.OTHER)
internal class Kiutaku(context: MangaLoaderContext) :
    GalleryParser(context, MangaParserSource.KIUTAKU, "kiutaku.com") {

    companion object {
        private val lock = Any()
        private var lastImageRequestTime = 0L
        private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url.toString()

        if (IMAGE_EXTENSIONS.any { url.endsWith(it, ignoreCase = true) }) {
            // shortcut: OkHttp interceptors are synchronous; move rate limiting into coroutine callers if dispatcher pressure grows.
            val wait = synchronized(lock) {
                val now = System.currentTimeMillis()
                val delayMs = (500L - (now - lastImageRequestTime)).coerceAtLeast(0L)
                lastImageRequestTime = now + delayMs
                delayMs
            }
            if (wait > 0 && !chain.call().isCanceled()) {
                try {
                    Thread.sleep(wait)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }

        return chain.proceed(request)
    }
}
