package org.zeravrix.cataloge.rs.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaParser
import org.zeravrix.cataloge.rs.core.AbstractMangaParser
import org.zeravrix.cataloge.rs.model.*
import org.zeravrix.cataloge.rs.util.suspendlazy.suspendLazy

public class LinkResolver internal constructor(
	private val context: MangaLoaderContext,
	public val link: HttpUrl,
) {

	private val source = suspendLazy(Dispatchers.Default, ::resolveSource)

	public suspend fun getSource(): MangaParserSource? = source.get()

	public suspend fun getManga(): Manga? {
		val parser = context.newParserInstance(source.get() ?: return null)
		return parser.resolveLink(this, link) ?: resolveManga(parser)
	}

	private suspend fun resolveSource(): MangaParserSource? = runInterruptible(Dispatchers.Default) {
		val index = domainIndex(context)
		index[link.host] ?: link.topPrivateDomain()?.let(index::get)
	}

	internal suspend fun resolveManga(
		parser: MangaParser,
		url: String = link.toString().toRelativeUrl(link.host),
		id: Long = parser.generateUid(url),
		title: String = STUB_TITLE,
	): Manga? = resolveBySeed(
		parser,
		Manga(
			id = id,
			title = title,
			altTitles = emptySet(),
			url = url,
			publicUrl = link.toString(),
			rating = RATING_UNKNOWN,
			contentRating = null,
			coverUrl = "",
			tags = emptySet(),
			state = null,
			authors = emptySet(),
			largeCoverUrl = null,
			description = null,
			chapters = null,
			source = parser.source,
		),
	)

	private suspend fun resolveBySeed(parser: MangaParser, s: Manga): Manga? {
		val seed = parser.getDetails(s)
		if (!parser.filterCapabilities.isSearchSupported) {
			return seed.takeUnless { it.chapters.isNullOrEmpty() }
		}
		val query = when {
			seed.title != STUB_TITLE && seed.title.isNotEmpty() -> seed.title
			seed.altTitles.isNotEmpty() -> seed.altTitles.first()
			seed.authors.isNotEmpty() -> seed.authors.first()
			else -> return seed // unfortunately we do not know a real manga title so unable to find it
		}
		val resolved = runCatchingCancellable {
			val list = parser.getList(0, parser.bestSortOrder(), MangaListFilter(query = query))
			list.singleOrNull { manga -> isSameUrl(manga.publicUrl) }
		}.getOrNull()
		if (resolved == null) {
			return seed
		}
		return runCatchingCancellable {
			parser.getDetails(resolved)
		}.getOrElse {
			resolved.copy(
				chapters = seed.chapters ?: resolved.chapters,
				description = seed.description ?: resolved.description,
				authors = seed.authors.ifEmpty { resolved.authors },
				tags = seed.tags + resolved.tags,
				state = seed.state ?: resolved.state,
				coverUrl = seed.coverUrl ?: resolved.coverUrl,
				largeCoverUrl = seed.largeCoverUrl ?: resolved.largeCoverUrl,
				altTitles = seed.altTitles + resolved.altTitles,
			)
		}
	}

	private fun isSameUrl(publicUrl: String): Boolean {
		if (publicUrl == link.toString()) {
			return true
		}
		val httpUrl = publicUrl.toHttpUrlOrNull() ?: return false
		return link.host == httpUrl.host
			&& link.encodedPath == httpUrl.encodedPath
	}

	private fun MangaParser.bestSortOrder(): SortOrder {
		val supported = availableSortOrders
		if (SortOrder.RELEVANCE in supported) {
			return SortOrder.RELEVANCE
		}
		if (this is AbstractMangaParser) {
			return defaultSortOrder
		}
		return SortOrder.entries.first { it in supported }
	}

	private companion object {

		const val STUB_TITLE = "Unknown manga"

		private val domainIndexLock = Any()

		@Volatile
		private var cachedDomainIndex: Map<String, MangaParserSource>? = null

		// Build once from static presetValues; prefer non-broken entries when domains collide.
		private fun domainIndex(context: MangaLoaderContext): Map<String, MangaParserSource> {
			cachedDomainIndex?.let { return it }
			return synchronized(domainIndexLock) {
				cachedDomainIndex ?: buildMap<String, MangaParserSource> {
					val entries = MangaParserSource.entries
					for (s in entries) {
						if (s.isBroken) continue
						for (d in context.newParserInstance(s).configKeyDomain.presetValues) {
							if (d !in this) put(d, s)
						}
					}
					for (s in entries) {
						if (!s.isBroken) continue
						for (d in context.newParserInstance(s).configKeyDomain.presetValues) {
							if (d !in this) put(d, s)
						}
					}
				}.also { cachedDomainIndex = it }
			}
		}
	}
}
