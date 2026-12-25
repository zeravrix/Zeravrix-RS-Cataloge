package org.zeravrix.cataloge.rs.site.wpcomics.vi

import androidx.collection.ArrayMap
import kotlinx.coroutines.sync.withLock
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.exception.NotFoundException
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.site.wpcomics.WpComicsParser
import org.zeravrix.cataloge.rs.util.*
import java.util.EnumSet

@MangaSourceParser("NETTRUYEN1975", "NetTruyen1975", "vi")
internal class NetTruyen1975(context: MangaLoaderContext) :
	NetTruyenGlobalParser(context, MangaParserSource.NETTRUYEN1975)

internal abstract class NetTruyenGlobalParser(
	context: MangaLoaderContext,
	source: MangaParserSource,
) : WpComicsParser(context, source, GLOBAL_NETTRUYEN_DOMAIN, 20) {

	override val listUrl = "/tim-kiem-nang-cao"

	override val availableSortOrders: Set<SortOrder> = EnumSet.of(
		SortOrder.UPDATED,
		SortOrder.POPULARITY,
		SortOrder.RATING,
		SortOrder.NEWEST,
		SortOrder.ALPHABETICAL,
		SortOrder.ALPHABETICAL_DESC,
	)

	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isMultipleTagsSupported = true,
			isTagsExclusionSupported = true,
		)

	override suspend fun getFilterOptions() = super.getFilterOptions().copy(
		availableStates = EnumSet.of(MangaState.ONGOING, MangaState.FINISHED, MangaState.PAUSED, MangaState.ABANDONED),
	)

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		val response =
			when {
				!filter.query.isNullOrEmpty() -> {
					val url = buildString {
						append("https://")
						append(domain)
						append("/search")
						append('/')
						append(page.toString())
						append('/')
						append("?keyword=")
						append(filter.query.urlEncoded())
					}

					val result = runCatchingCancellable { webClient.httpGet(url) }
					val exception = result.exceptionOrNull()
					if (exception is NotFoundException) {
						return emptyList()
					}
					result.getOrThrow()
				}

				else -> {
					val url = buildString {
						append("https://")
						append(domain)
						append(listUrl)

						append('/')
						append(page.toString())
						append('/')

						val tagQuery = filter.tags.joinToString(",") { it.key }
						append("?genres=")
						append(tagQuery)

						val tagQueryExclude = filter.tagsExclude.joinToString(",") { it.key }
						append("&notGenres=")
						append(tagQueryExclude)

						append("&sex=All")

						filter.states.oneOrThrowIfMany()?.let {
							append("&status=")
							append(
								when (it) {
									MangaState.ONGOING -> "on-going"
									MangaState.FINISHED -> "completed"
									MangaState.PAUSED -> "on-hold"
									MangaState.ABANDONED -> "canceled"
									else -> "-1"
								},
							)
						}

						append("&chapter_count=0")

						append("&sort=")
						append(
							when (order) {
								SortOrder.UPDATED -> "latest-updated"
								SortOrder.POPULARITY -> "views"
								SortOrder.NEWEST -> "new"
								SortOrder.RATING -> "score"
								SortOrder.ALPHABETICAL -> "az"
								SortOrder.ALPHABETICAL_DESC -> "za"
								else -> null
							},
						)
					}

					webClient.httpGet(url)
				}
			}

		val tagMap = getOrCreateTagMap()
		return parseMangaList(response.parseHtml(), tagMap)
	}

	override suspend fun getOrCreateTagMap(): ArrayMap<String, MangaTag> = mutex.withLock {
		tagCache?.let { return@withLock it }
		val doc = webClient.httpGet(listUrl.toAbsoluteUrl(domain)).parseHtml()
		val tagItems = doc.select("div.genre-item")
		val result = ArrayMap<String, MangaTag>(tagItems.size)
		for (item in tagItems) {
			val title = item.text()
			val key = item.selectFirstOrThrow("span").attr("data-id")
			if (key.isNotEmpty() && title.isNotEmpty()) {
				result[title] = MangaTag(title = title, key = key, source = source)
			}
		}
		tagCache = result
		result
	}

	override suspend fun getPages(chapter: MangaChapter): List<MangaPage> {
		val fullUrl = chapter.url.toAbsoluteUrl(domain)
		val doc = webClient.httpGet(fullUrl).parseHtml()
		val parentDiv = doc.select("div.page-chapter#page_2").firstOrNull()?.parent()
			?: doc.parseFailed("NetTruyen reader container not found")
		val images = parentDiv.select("div.page-chapter img")
		if (images.isEmpty()) doc.parseFailed("NetTruyen reader contains no page images")
		// Avoid HEAD probes; image CDNs frequently reject HEAD with 405.
		val attributes = arrayOf("data-original", "data-src", "data-lazy-src", "src")
		val encountered = HashSet<String>(images.size)
		return images.mapIndexed { index, img ->
			val url = attributes.firstNotNullOfOrNull { attr ->
				img.attrOrNull(attr)?.takeUnless { it.startsWith('#') || it.startsWith('?') }
					?.let { img.attrAsRelativeUrlOrNull(attr) }
			} ?: img.parseFailed("NetTruyen missing page URL at position ${index + 1}")
			if (!encountered.add(url)) img.parseFailed("NetTruyen duplicate page at position ${index + 1}")
			MangaPage(
				id = generateUid(url),
				url = url,
				preview = null,
				source = source,
			)
		}
	}
}
