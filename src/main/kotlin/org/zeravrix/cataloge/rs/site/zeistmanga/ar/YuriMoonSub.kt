package org.zeravrix.cataloge.rs.site.zeistmanga.ar

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.zeistmanga.ZeistMangaParser
import org.zeravrix.cataloge.rs.model.ContentType

@MangaSourceParser("YURIMOONSUB", "Yurimoonsub.blogspot.com", "ar", type = ContentType.HENTAI)
internal class YuriMoonSub(context: MangaLoaderContext) :
	ZeistMangaParser(context, MangaParserSource.YURIMOONSUB, "yurimoonsub.blogspot.com")
