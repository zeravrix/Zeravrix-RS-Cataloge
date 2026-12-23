package org.zeravrix.cataloge.rs.site.mangareader.ar

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*
import org.zeravrix.cataloge.rs.util.json.*

@MangaSourceParser("NORMOYUN", "MangaSwat", "ar")
internal class Normoyun(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.NORMOYUN, 20) {

	override val configKeyDomain = ConfigKey.Domain("meshmanga.com")
	override val availableSortOrders = setOf(SortOrder.UPDATED, SortOrder.POPULARITY)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	private val api = "https://appswat.com/v2/api/v2"

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val url = buildString {
			append("$api/series/?page=$page&page_size=$pageSize")
			filter.query?.let { append("&search=").append(it.urlEncoded()) }
			if (order == SortOrder.POPULARITY) append("&order_by=-followers_count")
		}
		return webClient.httpGet(url).parseJson().getJSONArray("results").mapJSON { item ->
			val path = "/series/${item.getLong("id")}"
			val poster = item.optJSONObject("poster")
			Manga(
				id = generateUid(path), title = item.getString("title"), url = path,
				publicUrl = path.toAbsoluteUrl(domain), source = source,
				coverUrl = poster?.getStringOrNull("medium") ?: poster?.getStringOrNull("thumbnail"),
				rating = RATING_UNKNOWN, state = null, contentRating = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val id = manga.url.takeIf { it.startsWith("/series/") }?.removePrefix("/series/")?.toLongOrNull()
			?: throw ParseException("Unrecognized Swat series link", manga.url)
		val info = webClient.httpGet("$api/series/$id/").parseJson()
		val chapters = ArrayList<MangaChapter>()
		val seen = HashSet<Long>()
		var page = 1
		do {
			val url = "$api/series/$id/chapters/?order_by=-order&page_size=200&page=$page"
			val response = webClient.httpGet(url).parseJson()
			val before = chapters.size
			response.getJSONArray("results").mapJSONTo(chapters) { item ->
				val chapterId = item.getLong("id")
				if (!seen.add(chapterId)) throw ParseException("Repeated Swat chapter", url)
				val path = "/chapter/$chapterId"
				MangaChapter(
					id = generateUid(path), url = path, source = source,
					number = item.getFloatOrDefault("chapter", 0f), title = item.getStringOrNull("title"),
					volume = 0, uploadDate = 0L, scanlator = null, branch = null,
				)
			}
			val total = response.getInt("count")
			if (response.isNull("next")) {
				if (chapters.size != total) throw ParseException("Incomplete Swat chapter list", url)
				break
			}
			if (before == chapters.size || chapters.size >= total) {
				throw ParseException("Inconsistent Swat pagination", url)
			}
			page++
		} while (true)
		return manga.copy(description = info.getStringOrNull("story"), chapters = chapters.asReversed())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val id = chapter.url.takeIf { it.startsWith("/chapter/") }?.removePrefix("/chapter/")?.toLongOrNull()
			?: throw ParseException("Unrecognized Swat chapter link", chapter.url)
		val url = "$api/chapters/$id/"
		val data = webClient.httpGet(url).parseJson()
		val images = data.getJSONArray("images").mapJSON { it }.sortedBy { it.getInt("order") }
		if (images.isEmpty() || images.size != data.getInt("images_count")) {
			throw ParseException("Incomplete Swat chapter", url)
		}
		val seen = HashSet<String>()
		return images.mapIndexed { index, image ->
			val src = image.getString("image")
			if (image.getInt("order") != index + 1 || !src.startsWith("https://") || !seen.add(src)) {
				throw ParseException("Invalid Swat page", url)
			}
			MangaPage(id = generateUid("$id/$index"), url = src, preview = null, source = source)
		}
	}
}
