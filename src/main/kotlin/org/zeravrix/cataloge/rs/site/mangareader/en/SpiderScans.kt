package org.zeravrix.cataloge.rs.site.mangareader.en

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*

@Broken
@MangaSourceParser("SPIDERSCANS", "SpiderScans", "en")
internal class SpiderScans(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.SPIDERSCANS, "spiderscans.xyz", pageSize = 24, searchPageSize = 24) {
	override val selectMangaList = ".manga-card:has(a[href]), a.manga-card[href], article:has(h2 a[href*=/manga/])"
	override val selectMangaListImg = "img.manga-card-img"
	override val selectMangaListTitle = ".manga-card-title, h2 a"
	override val selectPage = "img.reader-page-img"
	override val availableSortOrders = setOf(SortOrder.UPDATED, SortOrder.POPULARITY, SortOrder.NEWEST, SortOrder.RATING, SortOrder.ALPHABETICAL)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)

	override suspend fun getFilterOptions() = MangaListFilterOptions(
		availableStates = setOf(MangaState.ONGOING, MangaState.FINISHED, MangaState.PAUSED),
		availableContentTypes = setOf(ContentType.MANGA, ContentType.MANHWA, ContentType.MANHUA),
	)

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val path = if (page == 1) "/" else "/page/$page/"
		val query = filter.query
		val url = if (!query.isNullOrEmpty()) {
			"https://$domain$path?s=${query.urlEncoded()}"
		} else buildString {
			append("https://$domain/manga${path}?sort=")
			append(when (order) {
				SortOrder.POPULARITY -> "popular"
				SortOrder.NEWEST -> "new"
				SortOrder.RATING -> "rating"
				SortOrder.ALPHABETICAL -> "az"
				else -> "latest"
			})
			when (filter.states.singleOrNull()) {
				MangaState.ONGOING -> append("&status=ongoing")
				MangaState.FINISHED -> append("&status=completed")
				MangaState.PAUSED -> append("&status=hiatus")
				else -> Unit
			}
			filter.types.singleOrNull()?.let { append("&type=").append(it.name.lowercase()) }
		}
		return parseMangaList(webClient.httpGet(url).parseHtml())
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		val chapters = doc.select(".chapter-list a.chapter-item[href]").mapChapters(reversed = true) { i, a ->
			val url = a.attrAsRelativeUrl("href")
			MangaChapter(
				id = generateUid(url), url = url, source = source,
				number = a.attr("data-chapter").toFloatOrNull() ?: (i + 1f),
				title = a.selectFirst(".chapter-title-text")?.textOrNull(),
				volume = 0, scanlator = null, uploadDate = 0, branch = null,
			)
		}
		return manga.copy(chapters = chapters, description = doc.selectFirst(".detail-synopsis")?.textOrNull())
	}
}
