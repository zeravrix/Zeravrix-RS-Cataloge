package org.zeravrix.cataloge.rs.site.mmrcms.id

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.mangareader.id.KomikuParser

@Broken
@MangaSourceParser("KOMIKID", "KomikId", "id")
internal class KomikId(context: MangaLoaderContext) :
	KomikuParser(context, MangaParserSource.KOMIKID, "api.komiku.org", 10) {
	override val listUrl = "/manga"
}
