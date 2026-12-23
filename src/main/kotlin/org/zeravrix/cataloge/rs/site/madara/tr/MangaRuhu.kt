package org.zeravrix.cataloge.rs.site.madara.tr

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

@Broken("Chapter access may be restricted")
@MangaSourceParser("MANGARUHU", "MangaRuhu", "tr")
internal class MangaRuhu(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.MANGARUHU, 48) {

	override val configKeyDomain = ConfigKey.Domain("ruhmanga.net")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query.orEmpty().trim()
		val base = if (query.isEmpty()) "/recently-updated/" else "/"
		val paging = if (page == 1) "" else "page/$page/"
		val search = if (query.isEmpty()) "" else "?s=${query.urlEncoded()}"
		val doc = webClient.httpGet("https://$domain$base$paging$search").parseHtml()
		val selector = if (query.isEmpty()) ".uk-panel h2.uk-h5" else "article h2.uk-h3"
		return doc.select("$selector a[href*=/manga/]").mapNotNull { link ->
			val path = link.attrAsRelativeUrl("href")
			if (!path.startsWith("/manga/") || path.trim('/').count { it == '/' } != 1) return@mapNotNull null
			val card = link.closest("article, .uk-panel")
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = link.text(), coverUrl = card?.selectFirst("img")?.src(),
				source = source, rating = RATING_UNKNOWN, contentRating = null, state = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}.distinctBy { it.id }
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val base = manga.url.removeSuffix("/")
		val chapters = LinkedHashMap<String, MangaChapter>()
		var page = 1
		do {
			val path = if (page == 1) "$base/" else "$base/bolum/page/$page/"
			val doc = webClient.httpGet(path.toAbsoluteUrl(domain)).parseHtml()
			val before = chapters.size
			for (link in doc.select(".chapter-item a.uk-link-toggle[href]")) {
				val href = link.attrAsRelativeUrl("href")
				if (!href.startsWith("$base/bolum-") || href in chapters) continue
				val title = link.selectFirst("h3")?.textOrNull()?.substringAfterLast("Bölüm ")
				chapters[href] = MangaChapter(
					id = generateUid(href), url = href, title = title, number = title?.replace(',', '.')?.toFloatOrNull() ?: 0f,
					volume = 0, branch = null, uploadDate = 0, scanlator = null, source = source,
				)
			}
			if (page > 1 && before == chapters.size) doc.parseFailed("Repeated RuhManga chapter batch")
			page++
			val more = doc.select("ul.uk-pagination a[href]").any {
				it.attrAsRelativeUrl("href").substringBefore('#') == "$base/bolum/page/$page/"
			}
		} while (more)
		return manga.copy(chapters = chapters.values.toList().asReversed())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		if (doc.selectFirst("h3:contains(Kilitli Bölüm)") != null) {
			throw ContentUnavailableException("RuhManga has locked this chapter")
		}
		return doc.selectOrThrow(".chapter-body img:not(.avatar)").map {
			val url = it.requireSrc().toRelativeUrl(domain)
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}
}
