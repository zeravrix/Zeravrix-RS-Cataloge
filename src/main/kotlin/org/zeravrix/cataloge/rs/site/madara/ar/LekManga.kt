package org.zeravrix.cataloge.rs.site.madara.ar

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.util.*

@MangaSourceParser("MANGALEK", "LekManga", "ar")
internal class LekManga(context: MangaLoaderContext) :
	ArabicArchive(context, MangaParserSource.MANGALEK, "mangaleknet.com", 30)

internal abstract class ArabicArchive(
	context: MangaLoaderContext,
	source: MangaParserSource,
	domain: String,
	pageSize: Int,
) : MadaraParser(context, source, domain, pageSize) {
	init {
		// The public archive is one-based, unlike Madara's AJAX feed.
		setFirstPage(1)
	}

	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val path = if (page == 1) "/" else "/page/$page/"
		val query = filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let { "?s=${it.urlEncoded()}" }.orEmpty()
		val doc = webClient.httpGet("https://$domain$path$query").parseHtml()
		val cards = doc.select("div.page-item-detail")
		if (cards.isEmpty() || doc.selectFirst("div.row.c-tabs-item__content") != null) return parseMangaList(doc)
		return cards.mapNotNull { card ->
			val link = card.selectFirst(".post-title a[href]") ?: card.selectFirst("a[href^=/manga/]") ?: return@mapNotNull null
			val href = link.attrAsRelativeUrl("href")
			if (!href.startsWith("/manga/") || href.trim('/').count { it == '/' } != 1) return@mapNotNull null
			val title = card.selectFirst(".post-title")?.textOrNull() ?: return@mapNotNull null
			val score = card.selectFirst(".score")?.text()?.toFloatOrNull()?.takeIf { it in 0f..5f }
			Manga(
				id = generateUid(href), url = href, publicUrl = href.toAbsoluteUrl(domain), title = title,
				coverUrl = card.selectFirst(".item-thumb img")?.src(), rating = score?.div(5f) ?: RATING_UNKNOWN,
				altTitles = emptySet(), tags = emptySet(), state = null, authors = emptySet(),
				contentRating = if (card.selectFirst(".adult-confirm") != null) ContentRating.ADULT else null,
				source = source,
			)
		}.distinctBy { it.id }
	}
}
