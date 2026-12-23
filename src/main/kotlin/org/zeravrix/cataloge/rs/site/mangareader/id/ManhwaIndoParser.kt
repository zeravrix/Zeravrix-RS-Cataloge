package org.zeravrix.cataloge.rs.site.mangareader.id

import kotlinx.coroutines.ensureActive
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaChapter
import org.zeravrix.cataloge.rs.model.MangaPage
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*
import kotlin.coroutines.coroutineContext

@MangaSourceParser("MANHWAINDO", "ManhwaIndo", "id")
internal class ManhwaIndoParser(context: MangaLoaderContext) :
    MangaReaderParser(context, MangaParserSource.MANHWAINDO, "manhwaindo.one", pageSize = 30, searchPageSize = 10) {
    override val datePattern = "MMM d, yyyy"
    override val listUrl = "/series"

    override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
        val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
        val images = doc.select(selectPage).filterNot { it.attr("role") == "presentation" }
        if (images.isEmpty()) doc.parseFailed("ManhwaIndo expected reader images in $selectPage")
        // HEAD is optional on image servers. A failed GET must be handled by the image loader.
        val attributes = arrayOf("data-src", "data-cfsrc", "data-original", "data-cdn", "data-lazy-src",
            "original-src", "data-wpfc-original-src", "src")
        val encountered = HashSet<String>(images.size)
        return images.mapIndexed { index, image ->
            coroutineContext.ensureActive()
            val url = attributes.firstNotNullOfOrNull { attr ->
                image.attrOrNull(attr)?.takeUnless { it.startsWith('#') || it.startsWith('?') }
                    ?.let { image.attrAsAbsoluteUrlOrNull(attr) }
            } ?: image.parseFailed("ManhwaIndo missing page URL at position ${index + 1}")
            if (!encountered.add(url)) image.parseFailed("ManhwaIndo duplicate page at position ${index + 1}")
            MangaPage(generateUid(url), url, null, source)
        }
    }
}
