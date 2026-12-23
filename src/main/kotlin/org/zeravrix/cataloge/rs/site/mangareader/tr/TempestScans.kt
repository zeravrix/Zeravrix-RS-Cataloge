package org.zeravrix.cataloge.rs.site.mangareader.tr

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaListFilterCapabilities
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser

@MangaSourceParser("TEMPESTSCANS", "TempestScans", "tr")
internal class TempestScans(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.TEMPESTSCANS, "adumanga.com", pageSize = 20, searchPageSize = 10) {
	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isTagsExclusionSupported = false,
		)
}
