package org.zeravrix.cataloge.rs.site.madara.ar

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
import java.util.Collections
import java.util.LinkedHashMap

@MangaSourceParser("AZORAMOON", "AzoraMoon", "ar")
internal class AzoraMoon(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.AZORAMOON, 36) {

	// Retain URL-based bookmark IDs while the chapter API requires a numeric post ID.
	private val postIds = Collections.synchronizedMap(object : LinkedHashMap<String, Long>() {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 256
	})

	override val configKeyDomain = ConfigKey.Domain("azorafly.com")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query.orEmpty().urlEncoded()
		val url = "https://$domain/api/query?page=$page&perPage=$pageSize&searchTerm=$query&seriesType=&seriesStatus="
		return webClient.httpGet(url).parseJson().getJSONArray("posts").mapJSONNotNull { item ->
			if (item.optBoolean("isNovel") || item.optJSONArray("chapters")?.length() == 0) return@mapJSONNotNull null
			val path = "/series/${item.getString("slug")}"
			postIds[path] = item.getLong("id")
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = item.getString("postTitle"), source = source,
				coverUrl = item.getStringOrNull("featuredImage")?.toAbsoluteUrl(domain),
				rating = RATING_UNKNOWN, contentRating = null, state = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val path = manga.url.removeSuffix("/")
		if (postIds[path] == null) {
			getListPage(1, SortOrder.UPDATED, MangaListFilter(query = manga.title))
		}
		val postId = postIds[path] ?: throw ParseException("Cannot match saved Azora series", manga.publicUrl)
		val chapters = ArrayList<MangaChapter>()
		val seen = HashSet<String>()
		val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
		var offset = 0
		do {
			val url = "https://$domain/api/chapters?postId=$postId&skip=$offset&take=100&order=desc&userid="
			val json = webClient.httpGet(url).parseJson()
			val rows = json.getJSONObject("post").getJSONArray("chapters")
			val total = json.getInt("totalChapterCount")
			for (index in 0 until rows.length()) {
				val row = rows.getJSONObject(index)
				val chapterPath = "$path/${row.getString("slug")}"
				if (!seen.add(chapterPath)) throw ParseException("Repeated Azora chapter", url)
				if (!row.optBoolean("isAccessible") || row.optBoolean("isLocked")) continue
				chapters.add(MangaChapter(
					id = generateUid(chapterPath), url = chapterPath, source = source,
					number = row.getFloatOrDefault("number", 0f), title = row.getStringOrNull("title"),
					volume = 0, scanlator = null, branch = null,
					uploadDate = date.parseSafe(row.optString("createdAt").take(10)),
				))
			}
			offset += rows.length()
			if (offset > total || (rows.length() == 0 && offset < total)) {
				throw ParseException("Inconsistent Azora chapter count", url)
			}
		} while (offset < total)
		return manga.copy(chapters = chapters.asReversed())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		val seen = HashSet<String>()
		return doc.selectOrThrow("img[data-reader-page-image]").mapIndexed { i, img ->
			if (img.attr("data-reader-index").toIntOrNull() != i) doc.parseFailed("Unexpected Azora page order")
			val url = img.requireSrc()
			if (!seen.add(url)) doc.parseFailed("Repeated Azora page")
			MangaPage(id = generateUid("${chapter.url}/$i"), url = url, preview = null, source = source)
		}
	}
}
