package org.zeravrix.cataloge.rs.site.ar

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

import java.text.SimpleDateFormat
import java.util.Locale

@MangaSourceParser("TEAMXNOVEL", "TeamXNovel", "ar")
internal class TeamXNovel(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.TEAMXNOVEL, 40, searchPageSize = 10) {

	override val configKeyDomain = ConfigKey.Domain("fareeqx.com")
	override val availableSortOrders = setOf(SortOrder.UPDATED, SortOrder.POPULARITY)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query
		val path = when {
			!query.isNullOrBlank() -> "/search?keyword=${query.urlEncoded()}&page=$page"
			order == SortOrder.POPULARITY -> "/series?page=$page"
			else -> "/?page=$page"
		}
		val doc = webClient.httpGet("https://$domain$path").parseHtml()
		val cards = when {
			!query.isNullOrBlank() -> doc.select(".tx-grid a.tx-card[href]")
			order == SortOrder.POPULARITY -> doc.select(".listupd .bsx")
			else -> doc.select(".last-chapter .box")
		}
		return cards.mapNotNull { card ->
			val a = card.selectFirst("a[href*=/series/]") ?: return@mapNotNull null
			val href = a.attrAsRelativeUrl("href")
			val title = card.selectFirst(".tx-card-title, .tt, h3")?.textOrNull()
				?: card.selectFirst("img")?.attrOrNull("alt") ?: return@mapNotNull null
			Manga(
				id = generateUid(href), title = title, url = href, publicUrl = href.toAbsoluteUrl(domain),
				coverUrl = card.selectFirst("img")?.src(), source = source, rating = RATING_UNKNOWN,
				altTitles = emptySet(), tags = emptySet(), state = null, contentRating = null, authors = emptySet(),
			)
		}.distinctBy { it.id }
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val base = manga.url.toAbsoluteUrl(domain)
		val first = webClient.httpGet(base).parseHtml()
		val chapters = ArrayList<MangaChapter>()
		val seen = HashSet<String>()
		val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
		var page = 1
		do {
			val doc = if (page == 1) first else webClient.httpGet("$base?page=$page").parseHtml()
			val before = seen.size
			for (card in doc.select(".chapter-card")) {
				val link = card.selectFirst("a.chapter-link[href]") ?: continue
				val path = link.attrAsRelativeUrl("href")
				if (!path.startsWith("/series/") || !seen.add(path)) continue
				// A whole page can be locked while older chapters are still public.
				if (card.selectFirst(".fa-lock") != null) continue
				chapters.add(MangaChapter(
					id = generateUid(path), url = path, source = source,
					title = card.selectFirst(".chapter-title")?.textOrNull(),
					number = card.attr("data-number").toFloatOrNull() ?: path.substringAfterLast('/').toFloatOrNull() ?: 0f,
					uploadDate = date.parseSafe(card.attr("data-date").take(10)),
					volume = 0, scanlator = null, branch = null,
				))
			}
			val next = doc.select("ul.pagination a[href]").any {
				it.attr("href").substringAfter("page=", "").substringBefore('&').toIntOrNull() == page + 1
			}
			if (!next) break
			if (page > 1 && before == seen.size) throw ParseException("Repeated Team X chapter page", base)
			page++
		} while (true)
		return manga.copy(
			description = first.selectFirst(".review-content")?.html(),
			chapters = chapters.asReversed(),
		)
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		return doc.selectOrThrow(".image_list img, .image_list canvas[data-src]").map { img ->
			val url = img.requireSrc().toRelativeUrl(domain)
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}
}
