package org.zeravrix.cataloge.rs

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.util.generateUid

internal class RegistryTest {
    @Test
    fun generatedRegistryAndFactories() {
        val context = FixtureContext()
        val methods = mutableListOf("Key\tList handler\tDetails handler\tPages handler")
        val rows = MangaParserSource.entries.map { source ->
            val parser = context.newParserInstance(source)
            assertEquals(source, parser.source)
            val field = parser.javaClass.getDeclaredField("delegate").apply { isAccessible = true }
            val adapter = field.get(parser).javaClass
            val implementation = adapter.name.removePrefix("org.zeravrix.cataloge.rs.")
            val publicMethods = adapter.methods
            fun handler(name: String): String? = publicMethods.firstOrNull {
                it.name == name && !it.isBridge && !it.isSynthetic
            }?.declaringClass?.name?.removePrefix("org.zeravrix.cataloge.rs.")
            methods.add(listOf(source.name, handler("getListPage") ?: handler("getList"),
                handler("getDetails"), handler("getPages")).joinToString("\t"))
            listOf(source.name, source.title, source.locale, source.contentType.name, source.isBroken,
                parser.configKeyDomain.presetValues.joinToString("|"), implementation).joinToString("\t")
        }
        assertEquals(1257, rows.size)
        assertEquals(374, MangaParserSource.entries.take(1256).count { it.isBroken })
        assertEquals(MangaParserSource.DILAR, MangaParserSource.entries.last())
        assertEquals(true, MangaParserSource.DILAR.isBroken)
        val expected = requireNotNull(javaClass.getResource("/registry.tsv")).readText().lines().dropLast(1)
        assertEquals(expected.size, rows.size)
        rows.forEachIndexed { index, row -> assertEquals(expected[index], row, "Registry entry $index") }
        assertEquals(0, context.requests.size)
        val report = java.io.File("build/reports/adapter-handlers.tsv")
        report.parentFile.mkdirs()
        report.writeText(methods.joinToString("\n", postfix = "\n"))
        val ids = listOf("KUMAPAGE", "MANHWAINDO", "MANGADEX").map { key ->
            val parser = context.newParserInstance(MangaParserSource.valueOf(key))
            listOf(key, parser.generateUid("/title/7"), parser.generateUid("/chapter/42"),
                parser.generateUid("/pages/2.jpg"), parser.generateUid(987654321L)).joinToString("\t")
        }
        assertEquals(requireNotNull(javaClass.getResource("/ids.tsv")).readText().lines().dropLast(1), ids)
    }
}
