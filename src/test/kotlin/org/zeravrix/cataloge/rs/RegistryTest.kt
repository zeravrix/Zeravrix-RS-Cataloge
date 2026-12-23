package org.zeravrix.cataloge.rs

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.util.generateUid

internal class RegistryTest {
    @Test
    fun generatedRegistryAndFactories() {
        val context = FixtureContext()
        val rows = MangaParserSource.entries.map { source ->
            val parser = context.newParserInstance(source)
            assertEquals(source, parser.source)
            val field = parser.javaClass.getDeclaredField("delegate").apply { isAccessible = true }
            val implementation = field.get(parser).javaClass.name.removePrefix("org.zeravrix.cataloge.rs.")
            listOf(source.name, source.title, source.locale, source.contentType.name, source.isBroken,
                parser.configKeyDomain.presetValues.joinToString("|"), implementation).joinToString("\t")
        }
        assertEquals(1256, rows.size)
        assertEquals(374, MangaParserSource.entries.count { it.isBroken })
        val expected = requireNotNull(javaClass.getResource("/registry.tsv")).readText().lines().dropLast(1)
        assertEquals(expected.size, rows.size)
        rows.forEachIndexed { index, row -> assertEquals(expected[index], row, "Registry entry $index") }
        val ids = listOf("KUMAPAGE", "MANHWAINDO", "MANGADEX").map { key ->
            val parser = context.newParserInstance(MangaParserSource.valueOf(key))
            listOf(key, parser.generateUid("/title/7"), parser.generateUid("/chapter/42"),
                parser.generateUid("/pages/2.jpg"), parser.generateUid(987654321L)).joinToString("\t")
        }
        assertEquals(requireNotNull(javaClass.getResource("/ids.tsv")).readText().lines().dropLast(1), ids)
    }
}
