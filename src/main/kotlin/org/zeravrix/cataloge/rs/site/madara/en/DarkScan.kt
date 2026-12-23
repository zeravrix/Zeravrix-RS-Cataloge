package org.zeravrix.cataloge.rs.site.madara.en

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.madara.MadaraParser

@Broken
@MangaSourceParser("DARKSCAN", "Dark-Scan", "en")
internal class DarkScan(context: MangaLoaderContext) :
	MadaraParser(context, MangaParserSource.DARKSCAN, "dark-scan.com")
