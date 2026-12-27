package dev.omma.md3agent.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Device counterpart of the host migration test: the 12 -> 13 SQL runs
 * against a real SQLite database, and pinned ordering works through Room.
 * (androidx.test / room-testing artifacts are not available offline, so the
 * context comes from ActivityThread reflection and only junit is used.)
 */
class PinnedChatsDatabaseTest {
    private fun context(): Context {
        val activityThread = Class.forName("android.app.ActivityThread")
        val app = activityThread.getMethod("currentApplication").invoke(null)
        return app as Context
    }

    @Test
    fun migrationAddsPinnedAtColumnAndIndex() {
        val db = SQLiteDatabase.create(null)
        db.execSQL("CREATE TABLE chats (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
        db.execSQL("INSERT INTO chats (id, title) VALUES ('a', 'old chat')")
        PINNED_CHATS_MIGRATION_SQL.forEach(db::execSQL)

        val columns = mutableListOf<String>()
        db.rawQuery("PRAGMA table_info(chats)", null).use { cursor ->
            while (cursor.moveToNext()) columns += cursor.getString(1)
        }
        assertTrue("pinnedAt" in columns)
        db.rawQuery("SELECT pinnedAt FROM chats WHERE id = 'a'", null).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_chats_pinnedAt'",
            null,
        ).use { cursor -> assertTrue(cursor.moveToFirst()) }
        db.close()
    }

    @Test
    fun pinnedChatsSortFirst() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context(), AppDatabase::class.java).build()
        try {
            val dao = db.chatDao()
            fun chat(id: String, updatedAt: Long, pinnedAt: Long?) = ChatEntity(
                id = id,
                title = id,
                createdAt = updatedAt,
                updatedAt = updatedAt,
                providerId = null,
                modelId = null,
                pinnedAt = pinnedAt,
            )
            dao.insert(chat("newest", updatedAt = 300, pinnedAt = null))
            dao.insert(chat("old-pinned", updatedAt = 100, pinnedAt = 500))
            dao.insert(chat("new-pinned", updatedAt = 50, pinnedAt = 900))

            assertEquals(
                listOf("new-pinned", "old-pinned", "newest"),
                dao.observeSummaries().first().map { it.id },
            )

            dao.setPinned(listOf("new-pinned"), null)
            assertEquals(
                listOf("old-pinned", "newest", "new-pinned"),
                dao.observeSummaries().first().map { it.id },
            )
        } finally {
            db.close()
        }
    }
}
