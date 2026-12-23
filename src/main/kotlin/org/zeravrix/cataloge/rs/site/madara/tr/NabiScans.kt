package org.zeravrix.cataloge.rs.site.madara.tr

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.madara.MadaraParser
import org.zeravrix.cataloge.rs.Broken

@Broken
@MangaSourceParser("NABISCANS", "NabiScans", "tr")
internal class NabiScans(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.NABISCANS, "nabiscans.com") {
	override val datePattern = "d MMMM yyyy"
}
