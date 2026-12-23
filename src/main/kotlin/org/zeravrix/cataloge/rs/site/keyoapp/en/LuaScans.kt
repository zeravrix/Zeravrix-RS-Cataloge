package org.zeravrix.cataloge.rs.site.keyoapp.en

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*

@Broken("Only the public homepage and latest free chapter batch are available")
@MangaSourceParser("LUASCANS", "luaComic.net", "en")
internal class LuaScans(context: MangaLoaderContext) :
	PagedMangaParser(context, MangaParserSource.LUASCANS, 34) {

	override val configKeyDomain = ConfigKey.Domain("luacomic.org")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		// Only the home feed is server-rendered. Search within it and stop after one batch.
		if (page != 1) return emptyList()
		val doc = webClient.httpGet("https://$domain/").parseHtml()
		val query = filter.query.orEmpty().trim()
		return doc.select("a.text-xs[href^=/series/]").mapNotNull { link ->
			val path = link.attrAsRelativeUrl("href")
			if ('/' in path.removePrefix("/series/")) return@mapNotNull null
			val title = link.textOrNull() ?: return@mapNotNull null
			if (!title.contains(query, ignoreCase = true)) return@mapNotNull null
			val cover = link.parent()?.parent()?.selectFirst("a.block img")?.src()
			Manga(
				id = generateUid(path), url = path, publicUrl = path.toAbsoluteUrl(domain),
				title = title, source = source, coverUrl = cover, rating = RATING_UNKNOWN,
				altTitles = emptySet(), tags = emptySet(), authors = emptySet(), state = null, contentRating = null,
			)
		}.distinctBy { it.id }
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		val prefix = manga.url.removeSuffix("/") + "/chapter-"
		val chapters = doc.select("li a[href*=/chapter-]").mapNotNull { link ->
			val path = link.attrAsRelativeUrl("href")
			if (!path.startsWith(prefix) || link.select("span").none { it.ownText() == "Free" }) return@mapNotNull null
			val title = link.selectFirst("span")?.textOrNull()
			MangaChapter(
				id = generateUid(path), url = path, title = title, source = source, volume = 0,
				number = path.removePrefix(prefix).toFloatOrNull() ?: 0f,
				uploadDate = 0L, scanlator = null, branch = null,
			)
		}.distinctBy { it.id }.asReversed()
		return manga.copy(chapters = chapters, description = doc.selectFirst("meta[name=description]")?.attrOrNull("content"))
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		val seen = HashSet<String>()
		return doc.selectOrThrow("img[data-comic-page=true]").map { img ->
			val url = img.requireSrc().toRelativeUrl(domain)
			if (!seen.add(url)) doc.parseFailed("Repeated Lua page")
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}
}
