package org.zeravrix.cataloge.rs.site.iken

import org.jsoup.nodes.Document
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.zeravrix.cataloge.rs.exception.ParseException
import org.json.JSONArray
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.core.PagedMangaParser
import org.zeravrix.cataloge.rs.exception.ContentUnavailableException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.*
import org.zeravrix.cataloge.rs.util.json.*
import java.text.SimpleDateFormat
import java.util.*

internal abstract class IkenParser(
	context: MangaLoaderContext,
	source: MangaParserSource,
	domain: String,
	pageSize: Int = 18,
	protected val useAPI: Boolean = false
) : PagedMangaParser(context, source, pageSize) {

	override val configKeyDomain = ConfigKey.Domain(domain)

	protected val defaultDomain: String
		get() = if (useAPI) "api.$domain" else domain

	override fun onCreateConfig(keys: MutableCollection<ConfigKey<*>>) {
		super.onCreateConfig(keys)
		keys.add(userAgentKey)
	}

	override val availableSortOrders: Set<SortOrder> = EnumSet.of(SortOrder.POPULARITY)

	override val filterCapabilities: MangaListFilterCapabilities
		get() = MangaListFilterCapabilities(
			isSearchSupported = true,
			isSearchWithFiltersSupported = true,
			isMultipleTagsSupported = true,
		)

	override suspend fun getFilterOptions() = MangaListFilterOptions(
		availableTags = fetchAvailableTags(),
		availableStates = EnumSet.of(
			MangaState.ONGOING,
			MangaState.FINISHED,
			MangaState.ABANDONED,
			MangaState.UPCOMING,
		),
		availableContentTypes = EnumSet.of(
			ContentType.MANGA,
			ContentType.MANHUA,
			ContentType.MANHWA,
			ContentType.OTHER,
		),
	)

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val url = buildString {
			append("https://")
			append(defaultDomain)
			append("/api/query?page=")
			append(page)
			append("&perPage=18&searchTerm=")

			filter.query?.let {
				append(filter.query.urlEncoded())
			}

			if (filter.tags.isNotEmpty()) {
				append("&genreIds=")
				filter.tags.joinTo(this, ",") { it.key }
			}

			append("&seriesType=")
			filter.types.oneOrThrowIfMany()?.let {
				append(
					when (it) {
						ContentType.MANGA -> "MANGA"
						ContentType.MANHWA -> "MANHWA"
						ContentType.MANHUA -> "MANHUA"
						ContentType.OTHER -> "RUSSIAN"
						else -> ""
					},
				)
			}

			append("&seriesStatus=")
			filter.states.oneOrThrowIfMany()?.let {
				append(
					when (it) {
						MangaState.ONGOING -> "ONGOING"
						MangaState.FINISHED -> "COMPLETED"
						MangaState.UPCOMING -> "COMING_SOON"
						MangaState.ABANDONED -> "DROPPED"
						else -> ""
					},
				)
			}
		}
		return parseMangaList(webClient.httpGet(url).parseJson())
	}

	protected open fun parseMangaList(json: JSONObject): List<Manga> {
		return json.getJSONArray("posts").mapJSON {
			val url = "/series/${it.getString("slug")}"
			val isNsfwSource = it.getBooleanOrDefault("hot", false)
			val author = it.getStringOrNull("author")
			Manga(
				id = it.getLong("id"),
				url = url,
				publicUrl = url.toAbsoluteUrl(domain),
				coverUrl = it.getStringOrNull("featuredImage"),
				title = it.getString("postTitle"),
				altTitles = setOfNotNull(it.getStringOrNull("alternativeTitles")),
				description = it.getStringOrNull("postContent"),
				rating = RATING_UNKNOWN,
				tags = emptySet(),
				authors = setOfNotNull(author),
				state = when (it.getString("seriesStatus")) {
					"ONGOING" -> MangaState.ONGOING
					"COMPLETED" -> MangaState.FINISHED
					"DROPPED", "CANCELLED" -> MangaState.ABANDONED
					"COMING_SOON" -> MangaState.UPCOMING
					else -> null
				},
				source = source,
				contentRating = if (isNsfwSource) ContentRating.ADULT else null,
			)
		}
	}


	protected open val datePattern = "yyyy-MM-dd"

	override suspend fun getDetails(manga: Manga): Manga {
		val chapters = ArrayList<MangaChapter>()
		val dateFormat = SimpleDateFormat(datePattern, Locale.ENGLISH)
		val seen = HashSet<Long>()
		var offset = 0
		do {
			val url = "https://$defaultDomain/api/chapters?postId=${manga.id}&skip=$offset&take=900&order=desc&userid="
			val response = webClient.httpGet(url).parseJson()
			val post = response.getJSONObject("post")
			val rows = post.getJSONArray("chapters")
			val total = response.optInt("totalChapterCount", offset + rows.length())
			if (offset + rows.length() > total || (rows.length() == 0 && offset < total)) {
				throw ParseException("Inconsistent chapter count", url)
			}
			for (index in 0 until rows.length()) {
				val row = rows.getJSONObject(index)
				if (row.optBoolean("isLocked") || !row.optBoolean("isAccessible", true)) continue
				val id = row.getLong("id")
				if (!seen.add(id)) throw ParseException("Repeated chapter", url)
				val series = post.getStringOrNull("slug") ?: row.optJSONObject("mangaPost")?.getStringOrNull("slug")
					?: manga.url.trimEnd('/').substringAfterLast('/')
				chapters.add(MangaChapter(
					id = id, title = row.getStringOrNull("title"), number = row.getFloatOrDefault("number", 0f),
					volume = 0, url = "/series/$series/${row.getString("slug")}",
					scanlator = null, uploadDate = dateFormat.parseSafe(row.optString("createdAt").substringBefore('T')),
					branch = null, source = source,
				))
			}
			// Locked rows still count toward the provider's next offset.
			offset += rows.length()
		} while (offset < total)
		return manga.copy(chapters = chapters.asReversed())
	}

	protected open val selectPages = "main section img"

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val doc = webClient.httpGet(chapter.url.toAbsoluteUrl(domain)).parseHtml()
		if (doc.selectFirst("svg.lucide-lock") != null) throw ContentUnavailableException("Chapter is locked")
		val panels = doc.select("img[data-reader-page-image]")
		val urls = if (panels.isNotEmpty()) {
			panels.mapIndexed { index, panel ->
				if (panel.hasAttr("data-reader-index") && panel.attr("data-reader-index").toIntOrNull() != index) {
					doc.parseFailed("Unexpected reader image order")
				}
				panel.requireSrc()
			}
		} else doc.readerImages()
		val seen = HashSet<String>()
		return urls.map { url ->
			if (url.isBlank() || !seen.add(url)) doc.parseFailed("Invalid or repeated image")
			MangaPage(id = generateUid(url), url = url, preview = null, source = source)
		}
	}

	// Next can split one JSON field between script tags. Decode string chunks without executing them.
	private fun Document.readerImages(): List<String> {
		val chunks = StringBuilder()
		fun images(text: String): List<String>? {
			for (match in imageField.findAll(text)) {
				val rows = try {
					JSONTokener(text.substring(match.range.last + 1)).nextValue() as? JSONArray
				} catch (_: JSONException) {
					null
				} ?: continue
				if (rows.length() == 0 || rows.optJSONObject(0)?.has("url") != true) continue
				return List(rows.length()) { rows.getJSONObject(it).getString("url") }
			}
			return null
		}
		for (script in select("script")) {
			val data = script.data().trim()
			if (data.startsWith("self.__next_f.push([1,")) {
				val chunk = JSONArray(data.substringAfter("push(").substringBeforeLast(')'))
				chunks.append(chunk.getString(1))
			} else {
				images(data)?.let { return it }
			}
		}
		return images(chunks.toString()) ?: parseFailed("Missing public reader images")
	}

	private val imageField = Regex("""\"images\"\s*:\s*(?=\[)""")

	protected open suspend fun fetchAvailableTags(): Set<MangaTag> {
		val doc = webClient.httpGet("https://$domain/series").parseHtml()
		return doc.selectLastOrThrow("select").select("option[value]").mapNotNullToSet {
			val key = it.attrOrNull("value") ?: return@mapNotNullToSet null
			MangaTag(
				key = key,
                title = it.text().ifBlank { key }.toTitleCase(sourceLocale),
                source = source,
			)
		}
	}
}
