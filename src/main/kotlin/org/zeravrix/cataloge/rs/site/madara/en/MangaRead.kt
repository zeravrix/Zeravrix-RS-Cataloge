package org.zeravrix.cataloge.rs.site.madara.en

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.madara.MadaraParser

@MangaSourceParser("MANGAREAD", "MangaRead", "en")
internal class MangaRead(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.MANGAREAD, "www.mangaread.org") {
	override val tagPrefix = "genres/"
	override val datePattern = "dd.MM.yyyy"
}
