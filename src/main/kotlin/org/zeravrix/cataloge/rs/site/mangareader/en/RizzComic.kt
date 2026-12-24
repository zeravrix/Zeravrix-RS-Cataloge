package org.zeravrix.cataloge.rs.site.mangareader.en

import androidx.collection.ArrayMap
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.zeravrix.cataloge.rs.exception.ParseException
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*
import org.zeravrix.cataloge.rs.util.json.getFloatOrDefault
import org.zeravrix.cataloge.rs.util.json.getStringOrNull
import org.zeravrix.cataloge.rs.util.json.mapJSON
import org.zeravrix.cataloge.rs.util.suspendlazy.suspendLazy
import org.zeravrix.cataloge.rs.Broken
import java.util.*

@Broken
@MangaSourceParser("RIZZCOMIC", "RizzComic", "en")
internal class RizzComic(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.RIZZCOMIC, "rizzfables.com", pageSize = 50, searchPageSize = 20) {

	override val datePattern = "dd MMM yyyy"
	override val listUrl = "/series"
	override val availableSortOrders: Set<SortOrder> = EnumSet.of(
		SortOrder.ALPHABETICAL,
		SortOrder.UPDATED,
		SortOrder.NEWEST,
		SortOrder.POPULARITY,
		SortOrder.ALPHABETICAL_DESC,
	)

	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isMultipleTagsSupported = true,
			isSearchSupported = true,
			isTagsExclusionSupported = false,
		)

	private val filterUrl = "/Index/filter_series"
	private val searchUrl = "/Index/live_search"
	private var randomPartCache = suspendLazy(initializer = ::getRandomPart)
	private val randomPartRegex = Regex("""^(r\d+-)""")
	private val slugRegex = Regex("""[^a-z0-9]+""")
	private val searchMangaSelector = ".utao .uta .imgu, .listupd .bs .bsx, .listo .bs .bsx"
	private suspend fun getRandomPart(): String {
		val response = webClient.httpGet("https://$domain$listUrl").parseHtml()
		val url = response
			.selectFirstOrThrow(searchMangaSelector)
			.select("a").attr("href")

		val slug = url
			.removeSuffix("/")
			.substringAfterLast("/")

		return randomPartRegex.find(slug)?.groupValues?.get(1) ?: ""
	}

	override suspend fun getFilterOptions() = super.getFilterOptions().copy(
		availableStates = EnumSet.of(MangaState.ONGOING, MangaState.FINISHED, MangaState.PAUSED),
	)

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		if (page > 1) {
			return emptyList()
		}
		var url = "https://$domain$filterUrl"

		val payload = when {
			!filter.query.isNullOrEmpty() -> {
				url = "https://$domain$searchUrl"
				if (filter.query != "") {
					mapOf("search_value" to filter.query.trim())
				} else {
					null
				}
			}

			else -> {
				val state = filter.states.oneOrThrowIfMany()?.toPayloadValue() ?: "all"

				val genres = filter.tags.map { it.key }

				val form = ArrayMap<String, String>()
				form["StatusValue"] = state
				form["TypeValue"] = "all"
				form["OrderValue"] = order.toPayloadValue()

				genres.forEach { genre ->
					form["genres_checked[]"] = genre
				}
				form
			}
		}
		val body = if (payload != null) {
			webClient.httpPost(url, payload)
		} else {
			webClient.httpGet(url)
		}.parseRaw()
		val response = when (val result = JSONTokener(body).nextValue()) {
			is JSONArray -> result
			is JSONObject -> result.optJSONArray("data") ?: result.optJSONArray("results")
			else -> null
		} ?: throw ParseException("Missing RizzComic results", url)
		return response.mapJSON { j ->
			val title = j.getString("title")
			// The prefix already includes the trailing hyphen.
			val urlManga = "https://$domain$listUrl/${randomPartCache.get()}" + title.trim().lowercase()
				.replace(slugRegex, "-")
				.replace("-s-", "s-")
				.replace("-ll-", "ll-")
				.trim('-')
			val author = j.getStringOrNull("author")

			val manga = Manga(
				id = j.getLong("id"),
				title = title,
				altTitles = emptySet(), //j.getString("description"), TODO check
				url = urlManga.toRelativeUrl(domain),
				publicUrl = urlManga,
				rating = j.getFloatOrDefault("rating", -1f).takeIf { it in 0f..10f }?.div(10f) ?: RATING_UNKNOWN,
				contentRating = null,
				coverUrl = j.getStringOrNull("image_url")?.takeIf { it.isNotBlank() }?.let {
					if (it.startsWith("/") || it.startsWith("https://") || it.startsWith("http://")) {
						it.toAbsoluteUrl(domain)
					} else "https://$domain/assets/images/$it"
				},
				tags = setOf(),
				state = when (j.optString("status")) {
					"ongoing" -> MangaState.ONGOING
					"completed" -> MangaState.FINISHED
					"hiatus" -> MangaState.PAUSED
					else -> null
				},
				authors = setOfNotNull(author),
				source = source,
				description = j.getStringOrNull("long_description"),
			)
			manga

		}

	}

	private fun SortOrder.toPayloadValue(): String = when (this) {
		SortOrder.ALPHABETICAL -> "title"
		SortOrder.POPULARITY -> "popular"
		SortOrder.UPDATED -> "update"
		SortOrder.NEWEST -> "latest"
		SortOrder.ALPHABETICAL_DESC -> "titlereverse"
		else -> "all"
	}

	private fun MangaState.toPayloadValue(): String = when (this) {
		MangaState.ONGOING -> "ongoing"
		MangaState.FINISHED -> "completed"
		MangaState.PAUSED -> "hiatus"
		else -> "all"
	}

	override suspend fun getOrCreateTagMap(): Map<String, MangaTag> = mutex.withLock {
		tagCache?.let { return@withLock it }
		val url = "https://$domain/series"
		val doc = webClient.httpGet(url).parseHtml()

		val genreElements = doc.select("input.genre-item")

		val genres = genreElements.mapNotNull { element ->
			val id = element.attr("value")
			val name = element.nextElementSibling()?.text()

			if (id.isNotEmpty() && name != null) {
				MangaTag(
					key = id,
					title = name.toTitleCase(sourceLocale),
					source = source,
				)
			} else {
				null
			}
		}
		genres.associateByTo(ArrayMap(genres.size)) { it.title }.also { tagCache = it }
	}
}
