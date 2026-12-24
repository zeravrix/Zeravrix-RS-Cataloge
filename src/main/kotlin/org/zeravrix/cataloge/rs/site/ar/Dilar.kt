package org.zeravrix.cataloge.rs.site.ar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.zeravrix.cataloge.rs.network.OkHttpWebClient
import org.zeravrix.cataloge.rs.util.parseJson
import org.jsoup.HttpStatusException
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
import org.zeravrix.cataloge.rs.util.parseHtml
import org.zeravrix.cataloge.rs.util.src
import org.zeravrix.cataloge.rs.util.toAbsoluteUrl
import java.util.concurrent.TimeUnit

@Broken("Only chapters approved for free reading are supported")
@MangaSourceParser("DILAR", "Dilar", "ar")
internal class Dilar(context: MangaLoaderContext) : PagedMangaParser(context, MangaParserSource.DILAR, 30) {
	override val configKeyDomain = ConfigKey.Domain("dilar.tube")
	override val availableSortOrders = setOf(SortOrder.UPDATED)
	override val filterCapabilities = MangaListFilterCapabilities(isSearchSupported = true)
	override suspend fun getFilterOptions() = MangaListFilterOptions()

	private val separators = Regex("""[-_\s]+""")
	private val marks = Regex("""[\u0640\u064B-\u065F\u0670]""")
	private fun searchable(text: String) = text.replace(marks, "").replace(separators, " ").trim()
		.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي')

	private data class Series(val id: Long, val path: String, val title: String, val search: String)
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
				val parts = path.trimEnd('/').split('/')
				if (parts.size != 4 || parts[1] != "series" || parts[3].isBlank()) return@locations
				val id = parts[2].toLongOrNull() ?: return@locations
				val slug = ("https://$domain$path").toHttpUrlOrNull()?.pathSegments?.getOrNull(2) ?: return@locations
				val title = slug.replace(separators, " ").trim()
				if (title.isNotEmpty()) titles[id] = Series(id, path, title, searchable(title))
			}
			if (titles.isEmpty()) throw ParseException("Missing Dilar series", domain)
			series = titles.values.toList()
		}
		val query = searchable(filter.query.orEmpty())
		series.asSequence().filter { it.search.contains(query, ignoreCase = true) }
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
			val label = path.trimEnd('/').substringAfterLast('/')
			MangaChapter(
				id = generateUid(path), url = path, number = label.toFloatOrNull() ?: 0f, title = label,
				volume = 0, scanlator = null, uploadDate = 0, branch = null, source = source,
			)
		}.sortedBy { it.number }
		manga.copy(chapters = chapters)
	}

	// Page models can be persisted. Keep signed URLs only in this short-lived parser cache.
	private class Manifest(val urls: Map<Int, String>, val time: Long = System.nanoTime())
	private val readerMutex = Mutex()
	private val manifests = LinkedHashMap<String, Manifest>(4, 0.75f, true)
	private val pageMarker = "#dilar-page="

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		if (chapter.source != source) unavailable()
		return manifest(chapter.url).keys.map { order ->
			val id = generateUid(chapter.id.toString() + "/" + order)
			MangaPage(id, chapter.url + pageMarker + order, null, source)
		}
	}

	override suspend fun getPageUrl(page: MangaPage): String {
		if (page.source != source) unavailable()
		if (pageMarker !in page.url) {
			// Older catalogue versions returned direct links.
			val url = page.url.toHttpUrlOrNull() ?: unavailable()
			if (!url.isHttps || url.host != "dilar.tube" || url.port != 443 ||
				url.username.isNotEmpty() || url.password.isNotEmpty()) unavailable()
			return url.toString()
		}
		val order = page.url.substringAfterLast(pageMarker).toIntOrNull() ?: unavailable()
		return manifest(page.url.substringBeforeLast(pageMarker))[order] ?: unavailable()
	}

	private suspend fun manifest(path: String): Map<Int, String> = readerMutex.withLock {
		val now = System.nanoTime()
		val iterator = manifests.values.iterator()
		while (iterator.hasNext()) {
			if (now - iterator.next().time >= TimeUnit.MINUTES.toNanos(2)) iterator.remove()
		}
		manifests[path]?.let { return@withLock it.urls }
		val urls = loadManifest(path)
		if (manifests.size >= 3) manifests.remove(manifests.keys.first())
		manifests[path] = Manifest(urls)
		urls
	}

	private suspend fun loadManifest(path: String): Map<Int, String> {
		if (!path.startsWith("/reader/") || path.substringAfter("/reader/").substringBefore('/').toLongOrNull() == null ||
			path.contains("..") || '\\' in path
		) throw ParseException("Invalid Dilar reader link", domain)
		val reader = path.toAbsoluteUrl(domain)
		val target = reader.toHttpUrlOrNull()
		if (target == null || !target.isHttps || target.host != "dilar.tube" || target.port != 443 ||
			target.username.isNotEmpty() || target.password.isNotEmpty() || target.pathSegments.first() != "reader" ||
			target.pathSegments.count { it.isNotEmpty() } != 4 || target.query != null || target.fragment != null
		) throw ParseException("Invalid Dilar reader link", domain)
		val doc = try {
			webClient.httpGet(reader).parseHtml()
		} catch (e: HttpStatusException) {
			if (e.statusCode != 403) throw e
			unavailable()
		}
		// Only use page images explicitly published in reader markup. Never infer an asset path.
		val images = doc.select("#readerarea img, [data-reader] img[data-page], img[itemprop=contentUrl][data-page]")
		if (doc.selectFirst(".login-required, .content-blocked") != null) unavailable()
		if (images.isEmpty()) return freePages(target)
		val seen = HashSet<String>()
		return images.withIndex().associate { (index, img) ->
			val url = img.src()?.toHttpUrlOrNull()
			if (url == null || !url.isHttps || url.host != domain || url.port != 443 ||
				url.username.isNotEmpty() || url.password.isNotEmpty() || !seen.add(url.toString())
			) unavailable()
			index to url.toString()
		}
	}

	private fun unavailable(): Nothing =
		throw ContentUnavailableException("Dilar did not provide a free native chapter")

	// Keep server-issued credentials out of redirects and the HTTP cache.
	private val releases by lazy {
		OkHttpWebClient(context.httpClient.newBuilder().followRedirects(false)
			.followSslRedirects(false).cache(null).retryOnConnectionFailure(false).build(), source)
	}

	private suspend fun freePages(reader: HttpUrl): Map<Int, String> {
		val series = reader.pathSegments[1].toLongOrNull() ?: unavailable()
		val number = reader.pathSegments[3].toBigDecimalOrNull() ?: unavailable()
		val headers = Headers.Builder().add("Accept", "application/json")
			.add("Referer", reader.toString()).add("Cache-Control", "no-store").build()
		try {
			val index = releases.httpGet("https://dilar.tube/api/series/$series/chapters", headers).parseJson()
			val rows = index.optJSONArray("chapters") ?: unavailable()
			val entry = (0 until rows.length()).asSequence().map { rows.getJSONObject(it) }
				.firstOrNull { it.optString("chapter").toBigDecimalOrNull()?.compareTo(number) == 0 } ?: unavailable()
			val release = entry.optJSONArray("releases")?.optJSONObject(0)?.optString("id") ?: unavailable()
			if (!release.matches(Regex("[A-Za-z0-9_-]{1,128}")) || release == "null") unavailable()
			val api = "https://dilar.tube/api/chapters/$release"
			val request = headers.newBuilder().set("Referer", reader.newBuilder()
				.addQueryParameter("release", release).build().toString()).build()
			val grant = releases.httpPost("$api/unlock/free".toHttpUrl(), JSONObject(), request)
				.parseJson().optString("token").takeIf { it.isNotBlank() && it != "null" } ?: unavailable()
			val session = DilarSession()
			val auth = request.newBuilder().add("X-DH-Pub", session.publicKey)
				.add("X-Unlock-Free-Chapter", grant).build()
			val (media, assets) = session.read(releases.httpGet(api, auth).parseJson(), grant)
			val storage = assets.getString("storage_key").split('/')
			if (storage.any { it.isBlank() || it == "." || it == ".." || '\\' in it }) unavailable()
			val base = "https://dilar.tube/uploads/releases/".toHttpUrl().newBuilder()
			storage.forEach { base.addPathSegment(it) }
			val root = base.addPathSegment("hq").build()
			val rowsByOrder = sortedMapOf<Int, String>()
			val pages = assets.getJSONArray("pages")
			val files = HashSet<String>()
			for (i in 0 until pages.length()) {
				val page = pages.getJSONObject(i)
				val file = page.getString("url")
				val order = page.getInt("order")
				if (order < 0 || file.isBlank() || file == "." || file == ".." || '/' in file || '\\' in file ||
					!files.add(file) || rowsByOrder.put(order, file) != null) unavailable()
			}
			if (rowsByOrder.isEmpty()) unavailable()
			return rowsByOrder.mapValues { (_, file) ->
				val url = root.newBuilder().addPathSegment(file).addQueryParameter("t", media).build()
				url.toString()
			}
		} catch (e: HttpStatusException) {
			if (e.statusCode !in setOf(402, 403, 409, 423)) throw e
			unavailable()
		} catch (_: org.json.JSONException) {
			unavailable()
		} catch (_: java.security.GeneralSecurityException) {
			throw ParseException("Dilar could not authenticate the chapter response", reader.toString())
		} catch (_: IllegalArgumentException) {
			throw ParseException("Invalid Dilar chapter response", reader.toString())
		}
	}
}
