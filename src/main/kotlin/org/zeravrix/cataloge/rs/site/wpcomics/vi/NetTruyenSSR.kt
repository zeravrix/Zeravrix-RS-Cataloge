package org.zeravrix.cataloge.rs.site.wpcomics.vi

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.model.MangaParserSource

@MangaSourceParser("NETTRUYENSSR", "NetTruyenSSR", "vi")
internal class NetTruyenSSR(context: MangaLoaderContext) :
	NetTruyenGlobalParser(context, MangaParserSource.NETTRUYENSSR)
