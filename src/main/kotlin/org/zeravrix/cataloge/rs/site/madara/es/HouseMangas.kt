package org.zeravrix.cataloge.rs.site.madara.es

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*

@Broken("Not dead, changed template")
@MangaSourceParser("HOUSEMANGAS", "HouseMangas", "es")
internal class HouseMangas(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.HOUSEMANGAS, "visormanga.com", pageSize = 28, searchPageSize = 28) {
	override val selectMangaList = ".last-mangas-content .image-post a[href*=/manga/]"
	override val selectMangaListImg = "img.chapter-img"
	override val selectPage = ".image-alls img"
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)

	override suspend fun getFilterOptions() = MangaListFilterOptions()

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val query = filter.query?.let { "&search=${it.urlEncoded()}" }.orEmpty()
		return parseMangaList(webClient.httpGet("https://$domain/biblioteca?page=$page$query").parseHtml())
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		if (doc.selectFirst(".no-images-disponibles") != null && doc.selectFirst(selectPage) == null) {
			throw ContentUnavailableException("HouseMangas has no images for this chapter")
		}
		val seen = HashSet<String>()
		return doc.selectOrThrow(selectPage).map { img ->
			val url = img.requireSrc().toRelativeUrl(domain)
			if (!seen.add(url)) doc.parseFailed("Repeated HouseMangas page")
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val doc = webClient.httpGet(manga.url.toAbsoluteUrl(domain)).parseHtml()
		val chapters = doc.select(".li-manga-chapter a[href*=/leer/]").mapChapters(reversed = true) { i, a ->
			val url = a.attrAsRelativeUrl("href")
			val label = a.selectFirst(".chapter-li-a")?.textOrNull()
			MangaChapter(
				id = generateUid(url), url = url, source = source,
				number = label?.substringAfterLast(' ')?.toFloatOrNull() ?: (i + 1f),
				title = label, volume = 0, scanlator = null, uploadDate = 0, branch = null,
			)
		}
		return manga.copy(chapters = chapters, description = doc.selectFirst(".box-page-description")?.textOrNull())
	}
}
