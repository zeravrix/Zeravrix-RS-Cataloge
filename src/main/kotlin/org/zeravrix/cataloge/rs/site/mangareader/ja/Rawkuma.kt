// Adapted for ZERAVRIX from Kotatsu-Redo/kotatsu-parsers-redo e3c7c00 (GPL-3.0).
package org.zeravrix.cataloge.rs.site.mangareader.ja

import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.MangaSourceParser
import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.site.natsu.NatsuParser

@org.zeravrix.cataloge.rs.Broken
@MangaSourceParser("RAWKUMA", "Rawkuma", "ja")
internal class Rawkuma(context: MangaLoaderContext) :
	NatsuParser(context, MangaParserSource.RAWKUMA, pageSize = 24) {

	override val configKeyDomain = ConfigKey.Domain("rawkuma.net")
}
