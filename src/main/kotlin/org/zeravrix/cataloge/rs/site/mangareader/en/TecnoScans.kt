package org.zeravrix.cataloge.rs.site.mangareader.en

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaListFilterCapabilities
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser

@MangaSourceParser("TECNOSCANS", "TecnoScans", "en")
internal class TecnoScans(context: MangaLoaderContext) :
	MangaReaderParser(context, MangaParserSource.TECNOSCANS, "olyteconscans.xyz", pageSize = 20, searchPageSize = 10) {
	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isTagsExclusionSupported = false,
		)
}
