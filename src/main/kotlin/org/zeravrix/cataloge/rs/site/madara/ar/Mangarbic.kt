package org.zeravrix.cataloge.rs.site.madara.ar

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource

@Broken("Legacy MangaArabic registration redirects to Mangalek")
@MangaSourceParser("MANGARBIC", "MangaArabic", "ar")
internal class Mangarbic(context: MangaLoaderContext) :
	ArabicArchive(context, MangaParserSource.MANGARBIC, "mangaleknet.com", 30) {
	override val postReq = true
	override val datePattern = "yyyy/MM/dd"
}
