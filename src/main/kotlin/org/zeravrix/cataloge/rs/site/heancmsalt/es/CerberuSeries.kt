// Adapted for ZERAVRIX from Kotatsu-Redo/kotatsu-parsers-redo e3c7c00 (GPL-3.0).
package org.zeravrix.cataloge.rs.site.heancmsalt.es

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.Manga
import org.zeravrix.cataloge.rs.model.MangaListFilter
import org.zeravrix.cataloge.rs.model.MangaListFilterCapabilities
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.model.SortOrder
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.util.*

@org.zeravrix.cataloge.rs.Broken
@MangaSourceParser("LEGIONSCANS", "CerberusSeries", "es")
internal class CerberuSeries(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.LEGIONSCANS, "legionscans.com", pageSize = 20, searchPageSize = 10) {

	// Site is Themesia under the /wp WordPress path (no longer HeanCms).
	override val listUrl = "/wp/manga"

	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isTagsExclusionSupported = false,
		)

	override suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
		if (!filter.query.isNullOrEmpty()) {
			val url = buildString {
				append("https://")
				append(domain)
				append("/wp/page/")
				append(page)
				append("/?s=")
				append(filter.query.urlEncoded())
			}
			return parseMangaList(webClient.httpGet(url).parseHtml())
		}
		return super.getListPage(page, order, filter)
	}
}
