package org.zeravrix.cataloge.rs.site.ru

import androidx.collection.ArrayMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jsoup.nodes.Document
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*
import org.zeravrix.cataloge.rs.Broken
import java.util.*

@Broken
@MangaSourceParser("ACOMICS", "AComics", "ru", ContentType.COMICS)
internal class AComics(context: MangaLoaderContext) :
    PagedMangaParser(context, MangaParserSource.ACOMICS, pageSize = 10) {

    override val availableSortOrders: Set<SortOrder> = EnumSet.of(
        SortOrder.UPDATED,
        SortOrder.ALPHABETICAL,
        SortOrder.POPULARITY,
    )

    override val configKeyDomain = ConfigKey.Domain("acomics.ru")

    override val filterCapabilities: MangaListFilterCapabilities
        get() = MangaListFilterCapabilities(
            isMultipleTagsSupported = true,
            isSearchSupported = true,
        )

    init {
        paginator.firstPage = 0
        searchPaginator.firstPage = 0
    }

    override suspend fun getFilterOptions() = MangaListFilterOptions(
        availableTags = getOrCreateTagMap().values.toSet(),
        availableStates = EnumSet.of(MangaState.ONGOING, MangaState.FINISHED),
    )

    override suspend fun getListPage(
        page: Int,
        order: SortOrder,
        filter: MangaListFilter,
    ): List<Manga> {
        val url = buildString {
            append("https://")
            append(domain)
            when {
                !filter.query.isNullOrEmpty() -> {
                    if (page > 0) {
                        return emptyList()
                    }
                    append("/search?keyword=")
                    append(filter.query.urlEncoded())
                }

                else -> {
                    append("/comics?skip=")
                    append(page * pageSize)
                    append("&sort=")
                    append(
                        when (order) {
                            SortOrder.UPDATED -> "last_update"
                            SortOrder.ALPHABETICAL -> "serial_name"
                            SortOrder.POPULARITY -> "subscr_count"
                            else -> "last_update"
                        },
                    )

                    for (tag in filter.tags) append("&categories[]=").append(tag.key.urlEncoded())

                    if (filter.states.isNotEmpty()) {
                        append("&updatable=")
                        append(
                            filter.states.oneOrThrowIfMany().let {
                                when (it) {
                                    MangaState.ONGOING -> "yes"
                                    MangaState.FINISHED -> "no"
                                    else -> "0"
                                }
                            },
                        )
                    }
                }
            }
        }

        return parseMangaList(webClient.httpGet(url).parseHtml())
    }

    private fun parseMangaList(docs: Document): List<Manga> {
        return docs.select("section.serial-card, table.list-loadable").map {
            val a = it.selectFirst(".title a[href]") ?: it.selectFirstOrThrow("a[href]")
            val url = a.attrAsAbsoluteUrl("href").removeSuffix("/").removeSuffix("/about") + "/about"
            val cover = it.selectFirst("img")
            Manga(
                id = generateUid(url),
                url = url,
                title = a.textOrNull() ?: it.selectFirstOrThrow(".title").text(),
                altTitles = emptySet(),
                publicUrl = url,
                rating = RATING_UNKNOWN,
                contentRating = if (isNsfwSource) ContentRating.ADULT else null,
                coverUrl = cover?.attrAsAbsoluteUrlOrNull("data-real-src") ?: cover?.src(),
                tags = emptySet(),
                state = null,
                authors = emptySet(),
                source = source,
            )
        }
    }

    private var tagCache: ArrayMap<String, MangaTag>? = null
    private val mutex = Mutex()

    private suspend fun getOrCreateTagMap(): Map<String, MangaTag> = mutex.withLock {
        tagCache?.let { return@withLock it }
        val tagMap = ArrayMap<String, MangaTag>()
        val tagElements =
            webClient.httpGet("https://$domain/comics").parseHtml().select("label:has(input[name^=categories])")
        for (el in tagElements) {
            val name = el.text()
            if (name.isEmpty()) continue
            tagMap[name] = MangaTag(
                title = name,
                key = el.selectFirst("input")?.attrOrNull("value") ?: continue,
                source = source,
            )
        }
        tagCache = tagMap
        return@withLock tagMap
    }

    private suspend fun loadComic(url: String): Document {
        val doc = webClient.httpGet(url.toAbsoluteUrl(domain)).parseHtml()
        if (doc.selectFirst("section.serial-age-restriction") != null) {
            throw ContentUnavailableException("AComics requires age confirmation")
        }
        return doc
    }

    override suspend fun getDetails(manga: Manga): Manga {
        val doc = loadComic(manga.url)
        val tagMap = getOrCreateTagMap()
        val tags = doc.select("p.serial-about-badges .category").mapNotNullToSet { tagMap[it.text()] }
        val author = doc.selectFirst("p:contains(Автор оригинала:)")?.text()?.replace("Автор оригинала: ", "")
        return manga.copy(
            tags = tags,
            description = doc.selectFirst("section.serial-about-text p")?.text(),
            authors = setOfNotNull(author),
            chapters = listOf(
                MangaChapter(
                    id = manga.id,
                    title = manga.title,
                    number = 1f,
                    volume = 0,
                    url = manga.url.removeSuffix("/about") + "/",
                    scanlator = null,
                    uploadDate = 0,
                    branch = null,
                    source = source,
                ),
            ),
        )
    }

    override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
        val doc = loadComic(chapter.url + "1")
        val totalPages = doc.selectFirstOrThrow("span.number-with-name span.number, span.issueNumber").text()
            .substringAfterLast('/').trim().toInt()
        return (1..totalPages).map {
            val url = chapter.url + it
            MangaPage(
                id = generateUid(url),
                url = url,
                preview = null,
                source = source,
            )
        }
    }

    override suspend fun getPageUrl(page: MangaPage): String {
        val doc = loadComic(page.url)
        return doc.selectFirstOrThrow("img.issue, img#mainImage").requireSrc()
    }
}
