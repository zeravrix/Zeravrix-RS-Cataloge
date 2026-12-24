package org.zeravrix.cataloge.rs.site.madara.ar

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.HttpStatusException
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.exception.ParseException
import org.jsoup.nodes.Element
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.util.*

@MangaSourceParser("MANGALEK", "LekManga", "ar")
internal class LekManga(context: MangaLoaderContext) :
	ArabicArchive(context, MangaParserSource.MANGALEK, "mangaleknet.com", 30)

internal abstract class ArabicArchive(
	context: MangaLoaderContext,
	source: MangaParserSource,
	domain: String,
	pageSize: Int,
) : MadaraParser(context, source, domain, pageSize) {
	init {
		// The public archive is one-based, unlike Madara's AJAX feed.
		setFirstPage(1)
	}

	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	// Keep only the latest public page. Never replace an existing full chapter list.
	private data class Recent(val host: String, val books: List<Manga>, val time: Long = System.nanoTime(), val denied: Boolean = false)
	@Volatile private var recent: Recent? = null
	private fun recentArchive() = recent?.takeIf {
		it.host == domain && System.nanoTime() - it.time < java.util.concurrent.TimeUnit.MINUTES.toNanos(10)
	}

	private fun latestLinks(card: Element, series: String): List<MangaChapter> {
		val prefix = series.trimEnd('/') + "/"
		return card.select(".chapter-item a.btn-link[href], .chapter-item .chapter a[href]").mapNotNull { a ->
			val path = a.attrAsRelativeUrlOrNull("href")?.substringBefore('#') ?: return@mapNotNull null
			if (!path.startsWith(prefix)) return@mapNotNull null
			val slug = path.removePrefix(prefix).substringBefore('?').trimEnd('/')
			if (slug.isBlank() || '/' in slug || slug == "." || slug == "..") return@mapNotNull null
			val label = a.text().ifBlank { slug }
			val number = label.toFloatOrNull() ?: slug.toFloatOrNull() ?: return@mapNotNull null
			if (!number.isFinite() || number < 0) return@mapNotNull null
			MangaChapter(generateUid(path), label, number, 0, path, null, 0, null, source)
		}.distinctBy { it.id }.sortedBy { it.number }
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		if (domain != "mangaleknet.com") return super.getPages(chapter)
		val reader = chapter.url.toAbsoluteUrl(domain).toHttpUrlOrNull()
		if (reader == null || chapter.source != source || !reader.isHttps || reader.host != domain ||
			reader.port != 443 || reader.username.isNotEmpty() || reader.password.isNotEmpty() ||
			reader.pathSegments.firstOrNull() != "manga" || reader.pathSegments.count { it.isNotEmpty() } < 3
		) throw ParseException("Invalid Mangalek chapter", chapter.url)
		// Series details and published chapter URLs have independent availability.
		return try {
			super.getPages(chapter)
		} catch (e: HttpStatusException) {
			if (e.statusCode != 403) throw e
			throw ContentUnavailableException("Mangalek denied the chapter request")
		}
	}

	override suspend fun getDetails(manga: Manga): Manga {
		val archive = recentArchive()
		val preview = archive?.books?.find { it.id == manga.id && !it.chapters.isNullOrEmpty() }
		val fallback = if (manga.chapters.isNullOrEmpty()) preview?.let { manga.copy(chapters = it.chapters) } else manga
		if (archive?.denied == true && preview != null && fallback != null) return fallback
		return try {
			super.getDetails(manga)
		} catch (e: HttpStatusException) {
			if (e.statusCode != 403 || archive == null || preview == null || fallback == null) throw e
			if (recent === archive) recent = archive.copy(denied = true)
			fallback
		}
	}

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val path = if (page == 1) "/" else "/page/$page/"
		val term = filter.query?.trim().orEmpty()
		val query = if (term.isEmpty()) "" else "?s=" + term.urlEncoded()
		val archive = recentArchive()
		val matches = if (term.isNotEmpty() && page == 1) {
			archive?.books.orEmpty().filter { it.title.contains(term, ignoreCase = true) }
		} else emptyList()
		if (archive?.denied == true && matches.isNotEmpty()) return matches
		val doc = try {
			webClient.httpGet("https://$domain$path$query").parseHtml()
		} catch (e: HttpStatusException) {
			if (e.statusCode != 403 || matches.isEmpty()) throw e
			return matches
		}
		val cards = doc.select("div.page-item-detail")
		if (cards.isEmpty() || doc.selectFirst("div.row.c-tabs-item__content") != null) return parseMangaList(doc)
		val remember = domain == "mangaleknet.com" && page == 1 && query.isEmpty()
		val books = cards.mapNotNull { card ->
			val link = card.selectFirst(".post-title a[href]") ?: card.selectFirst("a[href^=/manga/]") ?: return@mapNotNull null
			val href = link.attrAsRelativeUrl("href")
			if (!href.startsWith("/manga/") || href.trim('/').count { it == '/' } != 1) return@mapNotNull null
			val title = card.selectFirst(".post-title")?.textOrNull() ?: return@mapNotNull null
			val score = card.selectFirst(".score")?.text()?.toFloatOrNull()?.takeIf { it in 0f..5f }
			Manga(
				id = generateUid(href), url = href, publicUrl = href.toAbsoluteUrl(domain), title = title,
				coverUrl = card.selectFirst(".item-thumb img")?.src(), rating = score?.div(5f) ?: RATING_UNKNOWN,
				altTitles = emptySet(), tags = emptySet(), state = null, authors = emptySet(),
				contentRating = if (card.selectFirst(".adult-confirm") != null) ContentRating.ADULT else null,
				source = source,
				chapters = if (remember) latestLinks(card, href).takeIf { it.isNotEmpty() } else null,
			)
		}.distinctBy { it.id }
		if (remember) recent = Recent(domain, books)
		return books
	}
}
