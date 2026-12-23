package org.zeravrix.cataloge.rs.site.ar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jsoup.parser.Parser
import org.jsoup.parser.StreamParser
import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.generateUid
import org.zeravrix.cataloge.rs.util.toAbsoluteUrl
import java.util.concurrent.TimeUnit

@Broken("Public catalogue and chapter links only. Read pages on Dilar.")
@MangaSourceParser("DILAR", "Dilar", "ar")
internal class Dilar(context: MangaLoaderContext) : PagedMangaParser(context, MangaParserSource.DILAR, 30) {
	override val configKeyDomain = ConfigKey.Domain("dilar.tube")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	private data class Series(val id: Long, val path: String, val title: String)
	private val mutex = Mutex()
	private var loadedAt = 0L
	private var series = emptyList<Series>()
	private var maps = emptyList<String>()
	private val ranges = HashMap<String, LongRange>()
	private var lastMap: String? = null
	private var lastChapters = emptyMap<Long, List<String>>()

	// Release each XML record after reading it. Reader maps contain up to 45,000 links.
	private suspend fun locations(path: String, accept: (String) -> Unit) = withContext(Dispatchers.IO) {
		val origin = "https://$domain"
		webClient.httpGet(origin + path).use { response ->
			StreamParser(Parser.xmlParser()).use { parser ->
				parser.parse(response.body.charStream(), origin)
				val selector = org.jsoup.select.QueryParser.parse("url, sitemap")
				var count = 0
				while (true) {
					val row = parser.selectNext(selector) ?: break
					if (++count > 50000) throw ParseException("Oversized sitemap", origin + path)
					if (count % 256 == 0) ensureActive()
					val location = row.selectFirst("loc")?.text().orEmpty()
					if (location.startsWith("$origin/")) accept(location.removePrefix(origin))
					row.remove()
				}
				if (count == 0) throw ParseException("Missing sitemap entries", origin + path)
			}
		}
	}

	private fun expired() = System.nanoTime() - loadedAt >= TimeUnit.MINUTES.toNanos(30)

	private fun refresh() {
		if (!expired() && (series.isNotEmpty() || maps.isNotEmpty())) return
		series = emptyList()
		maps = emptyList()
		ranges.clear()
		lastMap = null
		lastChapters = emptyMap()
		loadedAt = System.nanoTime()
	}

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> = mutex.withLock {
		refresh()
		if (series.isEmpty()) {
			val titles = LinkedHashMap<Long, Series>()
			locations("/sitemaps/sitemap-series.xml") { path ->
				val parts = path.split('/')
				if (parts.size != 4 || parts[1] != "series" || parts[3].isBlank()) return@locations
				val id = parts[2].toLongOrNull() ?: return@locations
				titles[id] = Series(id, path, parts[3].replace('-', ' '))
			}
			if (titles.isEmpty()) throw ParseException("Missing Dilar series", domain)
			series = titles.values.toList()
		}
		val query = filter.query.orEmpty().trim().replace('-', ' ')
		series.asSequence().filter { it.title.contains(query, ignoreCase = true) }
			.drop((page - 1) * pageSize).take(pageSize).map {
				Manga(
					id = generateUid(it.id), url = it.path, publicUrl = it.path.toAbsoluteUrl(domain),
					title = it.title, source = source, coverUrl = null, contentRating = null, rating = RATING_UNKNOWN,
					altTitles = emptySet(), authors = emptySet(), tags = emptySet(), state = null,
				)
			}.toList()
	}

	private suspend fun loadMap(path: String) {
		if (path == lastMap) return
		val rows = HashMap<Long, MutableList<String>>()
		var first = Long.MAX_VALUE
		var last = -1L
		locations(path) { link ->
			if (!link.startsWith("/reader/")) return@locations
			val id = link.substring(8).substringBefore('/').toLongOrNull() ?: return@locations
			if (id < last) throw ParseException("Unexpected Dilar index order", path)
			first = minOf(id, first)
			last = id
			rows.getOrPut(id) { ArrayList() }.add(link)
		}
		if (rows.isEmpty()) throw ParseException("Missing Dilar reader links", path)
		ranges[path] = first..last
		lastMap = path
		lastChapters = rows
	}

	override suspend fun getDetails(manga: Manga): Manga = mutex.withLock {
		refresh()
		val id = manga.url.removePrefix("/series/").substringBefore('/').toLongOrNull()
			?: throw ParseException("Invalid Dilar series", manga.url)
		if (maps.isEmpty()) {
			val indexes = sortedMapOf<Int, String>()
			val pattern = Regex("/sitemaps/sitemap-reader-([0-9]+)\\.xml")
			locations("/sitemap.xml") { path ->
				val n = pattern.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull() ?: return@locations
				indexes[n] = path
			}
			if (indexes.isEmpty()) throw ParseException("Missing Dilar reader index", domain)
			maps = indexes.values.toList().asReversed()
		}
		val links = LinkedHashSet<String>()
		// A series at the beginning of a file may also have chapters in the preceding file.
		for (path in maps) {
			val range = ranges[path]
			if (range == null || id in range) loadMap(path)
			val bounds = ranges.getValue(path)
			if (id in bounds) links.addAll(lastChapters[id].orEmpty())
			if (id > bounds.first) break
		}
		val chapters = links.map { path ->
			val label = path.substringAfterLast('/')
			MangaChapter(
				id = generateUid(path), url = path, number = label.toFloatOrNull() ?: 0f, title = label,
				volume = 0, scanlator = null, uploadDate = 0, branch = null, source = source,
			)
		}.sortedBy { it.number }
		manga.copy(chapters = chapters)
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> =
		throw ContentUnavailableException("Read this chapter on Dilar: ${chapter.url.toAbsoluteUrl(domain)}")
}
