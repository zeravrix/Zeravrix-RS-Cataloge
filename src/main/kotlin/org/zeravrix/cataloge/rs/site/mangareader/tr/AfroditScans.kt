package org.zeravrix.cataloge.rs.site.mangareader.tr

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*

@Broken
@MangaSourceParser("AFRODITSCANS", "AfroditScans", "tr")
internal class AfroditScans(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.AFRODITSCANS, "afroditscans.com", pageSize = 20, searchPageSize = 20) {
	override val selectMangaList = "div.grid > a[href^=/manga/]:has(h3)"
	override val selectMangaListTitle = "h3"
	override val selectMangaListImg = "img"
	override val selectPage = ".manga-reader-container .ep-item img"
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override val availableSortOrders = setOf(SortOrder.UPDATED)

	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query?.let { "&search=${it.urlEncoded()}" }.orEmpty()
		return parseMangaList(webClient.httpGet("https://$domain/manga?page=$page$query").parseHtml())
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		// The two featured buttons above the list repeat the first and last chapters.
		val chapters = doc.select("div.flex-col > a[title][href^=/manga/]").mapChapters(reversed = true) { i, a ->
			val url = a.attrAsRelativeUrl("href")
			MangaChapter(
				id = generateUid(url), url = url, source = source,
				number = url.substringAfterLast('/').toFloatOrNull() ?: (i + 1f),
				title = a.attrOrNull("title"), volume = 0, scanlator = null, uploadDate = 0, branch = null,
			)
		}
		return manga.copy(chapters = chapters)
	}
}
