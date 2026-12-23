package org.zeravrix.cataloge.rs.site.mangareader.en

import org.json.JSONArray
import org.json.JSONTokener
import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

@Broken("Public comic chapters only")
@MangaSourceParser("DRAKESCANS", "DrakeComic", "en")
internal class DrakeScans(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.DRAKESCANS, 24) {

	override val configKeyDomain = ConfigKey.Domain("drakecomic.net")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query?.let { "&q=${it.urlEncoded()}" }.orEmpty()
		val doc = webClient.httpGet("https://$domain/series?page=$page$query").parseHtml()
		return doc.select(".card-feedback").mapNotNull { card ->
			val link = card.selectFirst("a[href^=/series/comic/]:has(h3)") ?: return@mapNotNull null
			val path = link.attrAsRelativeUrl("href").substringBefore('?')
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = link.selectFirstOrThrow("h3").text(), coverUrl = card.selectFirst("img")?.src(),
				rating = RATING_UNKNOWN, source = source, contentRating = null, state = null,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(),
			)
		}.distinctBy { it.id }
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		val prefix = manga.url.removeSuffix("/") + "/chapter/"
		val chapters = doc.select("a[href*=/chapter/]").mapNotNull { link ->
			val path = link.attrAsRelativeUrl("href").substringBefore('?')
			if (!path.startsWith(prefix) || !link.text().startsWith("Chapter ", true)) return@mapNotNull null
			if (link.closest("[class~=group/row]")?.selectFirst(".lucide-lock") != null) return@mapNotNull null
			MangaChapter(
				id = generateUid(path), url = path, title = link.text(), source = source, volume = 0,
				number = path.removePrefix(prefix).toFloatOrNull() ?: 0f,
				uploadDate = 0L, scanlator = null, branch = null,
			)
		}.distinctBy { it.id }.sortedBy { it.number }
		return manga.copy(chapters = chapters, description = doc.selectFirst("meta[name=description]")?.attrOrNull("content"))
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		val panels = doc.select("[data-reader-stack] [data-page-number]")
		if (panels.isEmpty()) throw ContentUnavailableException("No public Drake reader available")
		// Only the first few panels have image tags. Read the public page list without executing scripts.
		val payload = buildString {
			for (script in doc.select("script")) {
				val text = script.data().trim()
				if (!text.startsWith("self.__next_f.push([1,")) continue
				val chunk = JSONArray(text.substringAfter("push(").substringBeforeLast(')'))
				append(chunk.getString(1))
			}
		}
		val data = payload.substringAfter("\"pages\":", "")
		if (!data.startsWith("[")) doc.parseFailed("Missing Drake pages")
		val rows = JSONTokener(data).nextValue() as? JSONArray ?: doc.parseFailed("Invalid Drake pages")
		if (rows.length() != panels.size) doc.parseFailed("Incomplete Drake chapter")
		val seen = HashSet<String>()
		return panels.mapIndexed { index, panel ->
			val row = rows.getJSONObject(index)
			if (row.optBoolean("isRedacted", true) || row.optBoolean("isEncrypted", true) ||
				row.optBoolean("hasStrips") || row.optBoolean("hasFragments") || row.optString("kind") != "CONTENT"
			) throw ContentUnavailableException("This chapter requires the Drake reader")
			val url = row.getString("imageUrl").toRelativeUrl(domain)
			if (row.getInt("pageNumber") != index + 1 || panel.attr("data-page-number").toIntOrNull() != index + 1 ||
				!url.startsWith("/uploads/series/") || !seen.add(url)
			) doc.parseFailed("Unexpected Drake page order or image")
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}
}
