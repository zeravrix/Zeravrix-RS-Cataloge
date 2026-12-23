package org.zeravrix.cataloge.rs.site.madara.ar

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource

@Broken
@MangaSourceParser("MANGASPARK", "Manga-Spark", "ar")
internal class Mangaspark(context: MangaLoaderContext) :
	ArabicArchive(context, MangaParserSource.MANGASPARK, "sparkmanga.net", 20) {
	override val postReq = true
	override val datePattern = "d MMMM، yyyy"
}
