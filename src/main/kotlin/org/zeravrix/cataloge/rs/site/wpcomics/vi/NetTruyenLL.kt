package org.zeravrix.cataloge.rs.site.wpcomics.vi

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource

@MangaSourceParser("NETTRUYENLL", "NetTruyenLL", "vi")
internal class NetTruyenLL(context: MangaLoaderContext) :
	NetTruyenGlobalParser(context, MangaParserSource.NETTRUYENLL)
