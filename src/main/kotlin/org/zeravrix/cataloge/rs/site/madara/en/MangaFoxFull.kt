package org.zeravrix.cataloge.rs.site.madara.en

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.madara.MadaraParser

@MangaSourceParser("MANGAFOXFULL", "MangaFoxFull", "en")
internal class MangaFoxFull(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.MANGAFOXFULL, "mangafoxfull.com") {
	override val postReq = true
}
