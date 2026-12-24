package org.zeravrix.cataloge.rs.site.madara.id

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

@Broken
@MangaSourceParser("HWAGO", "Hwago", "id")
internal class Hwago(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.HWAGO, 24) {
	override val configKeyDomain = ConfigKey.Domain("01.hwago.com")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query.orEmpty().trim()
		val route = if (query.isBlank()) "all-series?" else "browse?q=" + query.urlEncoded() + "&"
		val doc = webClient.httpGet("https://$domain/" + route + "sort=latest&lang=id&page=$page").parseHtml()
		return doc.select("a[href^=/comic/]:has(img)").mapNotNull { link ->
			if (link.closest("[aria-hidden=true]") != null) return@mapNotNull null
			val image = link.selectFirst("img:not([src*=flagcdn])") ?: return@mapNotNull null
			val title = image.attr("alt").ifBlank { link.text() }
			if (title.isBlank()) return@mapNotNull null
			val path = link.attrAsRelativeUrl("href")
			Manga(id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = title, coverUrl = image.src(), source = source, rating = RATING_UNKNOWN,
				contentRating = null, state = null, altTitles = emptySet(), tags = emptySet(), authors = emptySet())
		}.distinctBy { it.id }
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		val chapters = doc.select("a[data-chapter][href*=/read/]").mapNotNull { link ->
			val path = link.attrAsRelativeUrl("href")
			if (!path.startsWith("/read/")) return@mapNotNull null
			MangaChapter(generateUid(path), link.text(), link.attr("data-chapter").toFloatOrNull() ?: 0f,
				0, path, null, 0L, null, source)
		}.distinctBy { it.id }.sortedBy { it.number }
		return manga.copy(chapters = chapters)
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		return doc.selectOrThrow("img[alt^=Page ]").map {
			val url = it.requireSrc()
			if (url.contains("/api/image/p/")) doc.parseFailed("Unavailable page")
			MangaPage(generateUid(url), url, null, source)
		}
	}
}
