package org.zeravrix.cataloge.rs.site.wpcomics.vi

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource

@MangaSourceParser("NETTRUYENFE", "NetTruyenFE", "vi")
internal class NetTruyenFE(context: MangaLoaderContext) :
	NetTruyenGlobalParser(context, MangaParserSource.NETTRUYENFE)
