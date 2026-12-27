package dev.omma.md3agent.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ChatEntity::class, MessageEntity::class, FolderEntity::class, ProjectEntity::class, ProjectFileEntity::class, MemoryEntity::class, ReminderEntity::class, RevisionEntity::class],
    version = 15,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10, spec = MessageThreadMigration::class), AutoMigration(from = 10, to = 11)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun folderDao(): FolderDao
    abstract fun projectDao(): ProjectDao
    abstract fun reminderDao(): ReminderDao
    abstract fun revisionDao(): RevisionDao

    companion object {
        private const val FILE_NAME = "assistant.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
                .build()

        fun buildInMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }
}

/**
 * 13 -> 14: subagent chats (upstream). Our 13 is pinned chats on top of
 * projects (11 -> 12, 12 -> 13 above), upstream's 13 was parentChatId, so
 * this step is written by hand instead of taking upstream's AutoMigration:
 * the SQL matches the merged entity schema exactly (column types, index
 * name) so Room validation passes on upgrade from emy20 (v13).
 */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        SUBAGENT_CHATS_MIGRATION_SQL.forEach(db::execSQL)
    }
}

val SUBAGENT_CHATS_MIGRATION_SQL = listOf(
    "ALTER TABLE `chats` ADD COLUMN `parentChatId` TEXT",
    "ALTER TABLE `chats` ADD COLUMN `parentCallId` TEXT",
    "CREATE INDEX IF NOT EXISTS `index_chats_parentChatId` ON `chats` (`parentChatId`)",
)

/** 14 -> 15: per-subagent tool limits (upstream 14), on top of the merged 14. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        TOOL_LIMITS_MIGRATION_SQL.forEach(db::execSQL)
    }
}

val TOOL_LIMITS_MIGRATION_SQL = listOf(
    "ALTER TABLE `chats` ADD COLUMN `toolLimits` TEXT",
)
