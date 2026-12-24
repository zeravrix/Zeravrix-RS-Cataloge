package org.zeravrix.cataloge.rs.site.mangareader.en

import org.zeravrix.cataloge.rs.Broken
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.iken.IkenParser

@Broken
@MangaSourceParser("VOIDSCANS", "HiveToon", "en")
internal class VoidScans(context: MangaLoaderContext) :
	IkenParser(context, MangaParserSource.VOIDSCANS, "hivetoons.org", 18, true)
