package org.zeravrix.cataloge.rs.site.mangabox.en

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*
import org.zeravrix.cataloge.rs.util.json.*
import java.text.SimpleDateFormat
import java.util.Locale

@Broken("Public search unavailable")
@MangaSourceParser("MANGANATO", "Manganato", "en")
internal class Manganato(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.MANGANATO, 24) {

	override val configKeyDomain = ConfigKey.Domain("www.manganato.gg", "manganato.gg")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities()
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		if (!filter.query.isNullOrBlank()) return emptyList()
		val url = "https://$domain/genre/all?type=latest&state=all&page=$page"
		return webClient.httpGet(url).parseHtml().select(".list-comic-item-wrap").map { card ->
			val link = card.selectFirstOrThrow("h3 a[href]")
			val path = link.attrAsRelativeUrl("href")
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = link.text(), source = source, coverUrl = card.selectFirst("img")?.src(),
				rating = RATING_UNKNOWN, contentRating = null, state = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		// The static links include a carousel of unrelated series. Only use the series chapter feed.
		val slug = doc.selectFirstOrThrow("#chapter-list-container[data-comic-slug]").attr("data-comic-slug")
		if (!slug.matches(Regex("[a-zA-Z0-9_-]+"))) doc.parseFailed("Invalid manga slug")
		val chapters = ArrayList<MangaChapter>()
		val seen = HashSet<String>()
		val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
		do {
			val url = "https://$domain/api/manga/$slug/chapters?limit=50&offset=${chapters.size}"
			val data = webClient.httpGet(url).parseJson().getJSONObject("data")
			val paging = data.getJSONObject("pagination")
			val rows = data.getJSONArray("chapters")
			if (paging.getInt("offset") != chapters.size || (rows.length() == 0 && paging.getBoolean("has_more"))) {
				throw ParseException("Inconsistent chapter offset", url)
			}
			rows.mapJSONTo(chapters) { row ->
				val path = "/manga/$slug/${row.getString("chapter_slug")}"
				if (!seen.add(path)) throw ParseException("Duplicate chapter", url)
				MangaChapter(
					id = generateUid(path), url = path, source = source, volume = 0, branch = null, scanlator = null,
					title = row.getStringOrNull("chapter_name"), number = row.getFloatOrDefault("chapter_num", 0f),
					uploadDate = date.parseSafe(row.optString("updated_at").take(10)),
				)
			}
			val total = paging.getInt("total")
			if (chapters.size > total || paging.getBoolean("has_more") != (chapters.size < total)) {
				throw ParseException("Inconsistent chapter count", url)
			}
		} while (chapters.size < total)
		return manga.copy(chapters = chapters.asReversed(), description = doc.selectFirst(".description")?.textOrNull())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		return doc.selectOrThrow(".container-chapter-reader > img").map { img ->
			val url = img.requireSrc().toRelativeUrl(domain)
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}
}
