package org.zeravrix.cataloge.rs.site.id

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*
import java.text.SimpleDateFormat
import java.util.Locale

@MangaSourceParser("KUMAPAGE", "Kumapage", "id")
internal class Kumapage(context: MangaLoaderContext) :
    PagedMangaParser(context, MangaParserSource.KUMAPAGE, 14) {

    override val configKeyDomain = ConfigKey.Domain("www.kumapage.com")

    override fun onCreateConfig(keys: MutableCollection<ConfigKey<*>>) {
        super.onCreateConfig(keys)
        keys.add(userAgentKey)
    }

    override val availableSortOrders = setOf(SortOrder.UPDATED)
    override val filterCapabilities = MangaListFilterCapabilities(
        isMultipleTagsSupported = true,
        isSearchSupported = true,
        isSearchWithFiltersSupported = true,
    )

    override suspend fun getFilterOptions(): MangaListFilterOptions {
        val doc = webClient.httpGet("https://$domain/search").parseHtml()
        val tags = doc.select("select#genre option").mapNotNull { option ->
            val key = option.attrOrNull("value") ?: return@mapNotNull null
            val title = option.textOrNull() ?: return@mapNotNull null
            if (title == "All Genres" || key == "all") null else MangaTag(title, key, source)
        }
        return MangaListFilterOptions(availableTags = tags.toSet())
    }

    override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
        val query = filter.query
        if (!query.isNullOrEmpty()) {
            // This form provides no cursor. The WebClient map overload accepts pre-encoded values.
            if (page != searchPaginator.firstPage) return emptyList()
            val genre = filter.tags.oneOrThrowIfMany()?.key ?: "all"
            val form = mapOf("view" to "1", "keyword" to query.urlEncoded(), "genre" to genre.urlEncoded())
            val doc = webClient.httpPost("https://$domain/search-process/", form).parseHtml()
            return parseList(doc, search = true)
        }
        val url = "https://$domain/daftar-komik".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.toString())
        filter.tags.forEach { url.addQueryParameter("genre[]", it.title) }
        return parseList(webClient.httpGet(url.build()).parseHtml(), search = false)
    }

    // Keep the original URL as the hash input. Only resolve a copy for display and validation.
    private fun Element.identity(attribute: String): String? {
        val value = attrOrNull(attribute) ?: return null
        if (value.startsWith('#') || value.startsWith('?') || value == "/") return null
        return value.takeIf { attrAsAbsoluteUrlOrNull(attribute) != null }
    }

    private fun parseList(doc: Document, search: Boolean): List<Manga> {
        val selector = if (search) "div.item" else "div#daftar-komik a.ui.link"
        val cards = doc.select(selector)
        if (cards.isEmpty() && doc.selectFirst(".no-results, .empty-results") != null) return emptyList()
        val items = cards.mapNotNull { item ->
            val link = if (search) item.selectFirst("a.header") ?: return@mapNotNull null else item
            val url = link.identity("href") ?: return@mapNotNull null
            val title = (if (search) link else item.selectFirst("p.nama-full"))?.textOrNull()
                ?: link.parseFailed("Kumapage title missing in $selector")
            Manga(
                id = generateUid(url), url = url, publicUrl = link.attrAsAbsoluteUrl("href"),
                title = title, altTitles = emptySet(), authors = emptySet(),
                description = item.selectFirst("div.description p")?.text(),
                tags = emptySet(), rating = RATING_UNKNOWN, state = null,
                coverUrl = item.selectFirst(if (search) "div.image img" else "img")?.src(),
                contentRating = if (isNsfwSource) ContentRating.ADULT else null,
                source = source,
            )
        }
        if (items.isEmpty()) doc.parseFailed("Kumapage expected valid title links in $selector or an empty-results marker")
        return items.distinctBy { it.id }
    }

    override suspend fun getDetails(manga: Manga): Manga {
        val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
        val state = when (doc.selectFirst("div.detail-singular:has(p:contains(Status)) + p")?.text()) {
            "Active" -> MangaState.ONGOING
            "Completed", "Finished" -> MangaState.FINISHED
            else -> manga.state
        }
        val tags = doc.select("div.categories p.category").mapNotNull { tag ->
            val title = tag.textOrNull() ?: return@mapNotNull null
            MangaTag(title, tag.attrOrNull("data-id") ?: title, source)
        }.toSet()
        val adultTags = setOf("Adult", "Ecchi", "Hentai", "Incest", "Josei(W)", "Loli", "Netorare", "Smut", "Violence")
        val table = doc.selectFirstOrThrow("tbody#result-comic")
        val rows = table.select("tr").filterNot { it.hasClass("placeholder") && it.text().isBlank() }
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        val chapters = rows.asReversed().mapIndexed { index, row ->
            val url = row.selectFirst("td:nth-child(4) a")?.identity("href")
                ?: row.parseFailed("Kumapage chapter link missing at row ${rows.size - index}")
            MangaChapter(
                id = generateUid(url), title = row.selectFirst("td:nth-child(2)")?.text(),
                number = index + 1f, volume = 0, url = url, scanlator = null,
                uploadDate = date.parseSafe(row.selectFirst("td:nth-child(3)")?.text().orEmpty()),
                branch = null, source = source,
            )
        }
        return manga.copy(
            altTitles = setOfNotNull(doc.select("div.comic-details p").getOrNull(1)?.textOrNull()),
            description = doc.selectFirst("td:contains(Synopsis) + td")?.text(),
            state = state, tags = tags, chapters = chapters,
            contentRating = if (tags.any { it.title in adultTags }) ContentRating.ADULT else manga.contentRating,
        )
    }

    override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
        val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
        val images = doc.select("div.content_place img:not(.avatar):not([role=presentation])")
        if (images.isEmpty()) doc.parseFailed("Kumapage reader contains no page images")
        val encountered = HashSet<String>(images.size)
        return images.mapIndexed { index, image ->
            val url = image.identity("data-src") ?: image.identity("data-lazy-src") ?: image.identity("src")
                ?: image.parseFailed("Kumapage page ${index + 1} has no usable URL")
            if (!encountered.add(url)) image.parseFailed("Kumapage duplicate page at position ${index + 1}")
            MangaPage(generateUid(url), url, null, source)
        }
    }
}
