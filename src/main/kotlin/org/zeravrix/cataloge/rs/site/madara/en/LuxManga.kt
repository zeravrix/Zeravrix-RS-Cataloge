package org.zeravrix.cataloge.rs.site.madara.en

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

@Broken
@MangaSourceParser("LUXMANGA", "LuxManga", "en")
internal class LuxManga(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.LUXMANGA, 24) {
	override val configKeyDomain = ConfigKey.Domain("luxmanhwa.com")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()
	private val api get() = "https://api.$domain".toHttpUrl()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val url = api.newBuilder().addPathSegment("works").addQueryParameter("page", page.toString())
			.addQueryParameter("limit", "24")
		filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let { url.addQueryParameter("search", it) }
		val rows = webClient.httpGet(url.build()).parseJson().getJSONArray("data")
		return List(rows.length()) { i ->
			val item = rows.getJSONObject(i)
			val path = "/series/" + item.getString("id")
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = item.getString("title"), coverUrl = item.optString("cover_url").takeUnless { it.isBlank() || it == "null" }
					?.let { api.resolve(it)?.toString() },
				source = source, rating = RATING_UNKNOWN, contentRating = null, state = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val id = manga.url.substringAfterLast('/')
		val chapters = LinkedHashMap<String, MangaChapter>()
		val seen = hashSetOf<String>()
		var page = 1
		do {
			val url = api.newBuilder().addPathSegment("works").addPathSegment(id).addPathSegment("chapters")
				.addQueryParameter("page", page.toString()).addQueryParameter("limit", "100")
				.addQueryParameter("order", "desc").build()
			val result = webClient.httpGet(url).parseJson()
			val rows = result.getJSONArray("data")
			val total = result.getJSONObject("meta").getInt("total_pages")
			if (total > 500 || (page < total && rows.length() == 0)) error("Invalid LuxManga chapter pagination")
			for (i in 0 until rows.length()) {
				val item = rows.getJSONObject(i)
				val path = "/reader/" + item.getString("id")
				if (!seen.add(path)) error("Repeated LuxManga chapter")
				if (item.optInt("coins", -1) != 0) continue
				val number = item.getDouble("chapter_number").toFloat()
				chapters[path] = MangaChapter(generateUid(path), item.optString("title").takeUnless { it == "null" },
					number, 0, path, null, 0L, null, source)
			}
			page++
		} while (page <= total)
		return manga.copy(chapters = chapters.values.toList().asReversed())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val url = api.newBuilder().addPathSegment("chapters").addPathSegment(chapter.url.substringAfterLast('/')).build()
		val result = webClient.httpGet(url).parseJson()
		val images = result.optJSONArray("images")
		if (result.optInt("coins", -1) != 0 || images == null || images.length() == 0) {
			throw org.zeravrix.cataloge.rs.exception.ContentUnavailableException("No free pages for this chapter")
		}
		return List(images.length()) { i ->
			val path = images.getString(i)
			val image = api.resolve(path)?.takeIf { it.isHttps && path.isNotBlank() } ?: error("Invalid LuxManga page")
			MangaPage(generateUid(image.toString()), image.toString(), null, source)
		}
	}
}
