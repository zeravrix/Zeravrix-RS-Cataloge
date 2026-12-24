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
	private fun recentBooks() = recent?.takeIf {
		it.host == domain && System.nanoTime() - it.time < java.util.concurrent.TimeUnit.MINUTES.toNanos(10)
	}?.books.orEmpty()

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

	// A denied details request can still leave a public chapter link in the archive.
	// Ask the host to open only the exact chapter, never a redirect supplied by an error page.
	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		if (domain != "mangaleknet.com") return super.getPages(chapter)
		val reader = chapter.url.toAbsoluteUrl(domain).toHttpUrlOrNull()
		if (reader == null || chapter.source != source || !reader.isHttps || reader.host != domain ||
			reader.port != 443 || reader.username.isNotEmpty() || reader.password.isNotEmpty() ||
			reader.pathSegments.firstOrNull() != "manga" || reader.pathSegments.count { it.isNotEmpty() } < 3
		) throw ParseException("Invalid Mangalek chapter", chapter.url)
		val cached = recent?.denied == true && recentBooks().any { book ->
			book.chapters.orEmpty().any { it.url == chapter.url }
		}
		if (!cached) {
			try {
				return super.getPages(chapter)
			} catch (e: HttpStatusException) {
				if (e.statusCode != 403) throw e
			}
		}
		try {
			context.requestBrowserAction(this, reader.toString())
		} catch (_: UnsupportedOperationException) {
			throw ContentUnavailableException("Read this chapter on Mangalek: $reader")
		}
	}

	override suspend fun getDetails(manga: Manga): Manga = try {
		super.getDetails(manga)
	} catch (e: HttpStatusException) {
		if (e.statusCode != 403 || !manga.chapters.isNullOrEmpty()) throw e
		recent = recent?.copy(denied = true)
		val cached = recentBooks().find { it.id == manga.id && !it.chapters.isNullOrEmpty() } ?: throw e
		manga.copy(chapters = cached.chapters)
	}

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val path = if (page == 1) "/" else "/page/$page/"
		val query = filter.query?.trim()?.takeIf { it.isNotEmpty() }?.let { "?s=${it.urlEncoded()}" }.orEmpty()
		val term = filter.query?.trim().orEmpty()
		val matches = if (term.isNotEmpty() && page == 1) {
			recentBooks().filter { it.title.contains(term, ignoreCase = true) }.map { it.copy(chapters = null) }
		} else emptyList()
		if (recent?.denied == true && matches.isNotEmpty()) return matches
		val doc = try {
			webClient.httpGet("https://$domain$path$query").parseHtml()
		} catch (e: HttpStatusException) {
			if (e.statusCode != 403 || matches.isEmpty()) throw e
			return matches
		}
		val cards = doc.select("div.page-item-detail")
		if (cards.isEmpty() || doc.selectFirst("div.row.c-tabs-item__content") != null) return parseMangaList(doc)
		val previews = mutableMapOf<String, List<MangaChapter>>()
		val books = cards.mapNotNull { card ->
			val link = card.selectFirst(".post-title a[href]") ?: card.selectFirst("a[href^=/manga/]") ?: return@mapNotNull null
			val href = link.attrAsRelativeUrl("href")
			if (!href.startsWith("/manga/") || href.trim('/').count { it == '/' } != 1) return@mapNotNull null
			val title = card.selectFirst(".post-title")?.textOrNull() ?: return@mapNotNull null
			if (domain == "mangaleknet.com" && page == 1 && query.isEmpty()) {
				previews[href] = latestLinks(card, href)
			}
			val score = card.selectFirst(".score")?.text()?.toFloatOrNull()?.takeIf { it in 0f..5f }
			Manga(
				id = generateUid(href), url = href, publicUrl = href.toAbsoluteUrl(domain), title = title,
				coverUrl = card.selectFirst(".item-thumb img")?.src(), rating = score?.div(5f) ?: RATING_UNKNOWN,
				altTitles = emptySet(), tags = emptySet(), state = null, authors = emptySet(),
				contentRating = if (card.selectFirst(".adult-confirm") != null) ContentRating.ADULT else null,
				source = source,
			)
		}.distinctBy { it.id }
		if (domain == "mangaleknet.com" && page == 1 && query.isEmpty()) {
			recent = Recent(domain, books.map { it.copy(chapters = previews[it.url]) })
		}
		return books
	}
}
