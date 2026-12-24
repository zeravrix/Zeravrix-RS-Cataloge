package org.zeravrix.kotatsu

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.kotatsu.core.db.MangaDatabase
import org.zeravrix.kotatsu.core.db.entity.MangaEntity
import org.zeravrix.kotatsu.core.db.entity.MangaSourceEntity
import org.zeravrix.kotatsu.history.data.HistoryEntity

@RunWith(AndroidJUnit4::class)
class CatalogeDeviceTest {
    @Test
    fun pinnedSourcesAndReadingPositionSurviveReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "cataloge-test-${System.nanoTime()}.db"
        fun open() = Room.databaseBuilder(context, MangaDatabase::class.java, name).build()
        val keys = listOf("NORMOYUN", "TEAMXNOVEL", "MANGALEK", "AZORAMOON")
        try {
            open().use { db ->
                keys.forEachIndexed { index, key ->
                    val source = MangaParserSource.valueOf(key)
                    assertEquals("ar", source.locale)
                    db.getSourcesDao().upsert(MangaSourceEntity(key, true, index, 1, 0L, true, 0))
                    val id = index.toLong() + 1
                    db.getMangaDao().upsert(MangaEntity(
                        id, "Sample $index", null, "/title/$id", "https://fixture.invalid/title/$id",
                        -1f, false, null, "", null, null, null, key
                    ), null)
                    db.getHistoryDao().insert(HistoryEntity(id, 1L, 2L, id * 100, 3, 0.5f, 0.2f, 0L, 10))
                }
            }
            open().use { db ->
                assertEquals(keys.toSet(), db.getSourcesDao().findAllPinned().map { it.source }.toSet())
                assertEquals(keys.toSet(), db.getSourcesDao().findAllEnabledNames().toSet())
                for (id in 1L..keys.size.toLong()) {
                    val row = checkNotNull(db.getHistoryDao().find(id))
                    assertEquals(id * 100, row.chapterId)
                    assertEquals(3, row.page)
                    assertEquals(0.5f, row.scroll, 0f)
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }
}
