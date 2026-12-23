package org.zeravrix.cataloge.rs.site.madara.ar

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.util.parseHtml
import org.zeravrix.cataloge.rs.util.urlEncoded

@MangaSourceParser("MANGALEK", "LekManga", "ar")
internal class LekManga(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.MANGALEK, "mangaleknet.com", pageSize = 30) {
	init {
		// The public archive is one-based, unlike Madara's AJAX feed.
		setFirstPage(1)
	}

	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val path = if (page == 1) "/" else "/page/$page/"
		val query = filter.query?.let { "?s=${it.urlEncoded()}&post_type=wp-manga" }.orEmpty()
		return parseMangaList(webClient.httpGet("https://$domain$path$query").parseHtml())
	}
}
