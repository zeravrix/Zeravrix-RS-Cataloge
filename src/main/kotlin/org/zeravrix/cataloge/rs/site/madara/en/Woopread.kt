package org.zeravrix.cataloge.rs.site.madara.en

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.madara.MadaraParser

@MangaSourceParser("WOOPREAD", "Woopread", "en")
internal class Woopread(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.WOOPREAD, "woopread.com", 10) {
	override val listUrl = "series/"
	override val tagPrefix = "series-genres/"
}
