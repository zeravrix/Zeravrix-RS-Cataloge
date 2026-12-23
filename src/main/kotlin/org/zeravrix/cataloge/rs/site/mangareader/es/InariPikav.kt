package org.zeravrix.cataloge.rs.site.mangareader.es

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaListFilterCapabilities
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.mangareader.MangaReaderParser
import org.zeravrix.cataloge.rs.Broken

@Broken
@MangaSourceParser("INARIPIKAV", "InariPikav", "es")
internal class InariPikav(context: MangaLoaderContext) :
	MangaReaderParser(
		context,
		MangaParserSource.INARIPIKAV,
		"clubinari.org",
		pageSize = 10,
		searchPageSize = 10,
	) {
	override val filterCapabilities: MangaListFilterCapabilities
		get() = super.filterCapabilities.copy(
			isTagsExclusionSupported = false,
		)
}
