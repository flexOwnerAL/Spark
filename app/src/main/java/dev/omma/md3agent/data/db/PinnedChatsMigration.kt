package dev.omma.md3agent.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 12 -> 13: pinned chats. One nullable `chats.pinnedAt` column plus its index;
 * existing rows keep pinnedAt = NULL (not pinned). Purely additive, written by
 * hand (like 11 -> 12) so the exact SQL is reviewable and unit-testable; it
 * matches the entity schema (column type, index name) so Room validation passes.
 */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        PINNED_CHATS_MIGRATION_SQL.forEach(db::execSQL)
    }
}

val PINNED_CHATS_MIGRATION_SQL = listOf(
    "ALTER TABLE `chats` ADD COLUMN `pinnedAt` INTEGER",
    "CREATE INDEX IF NOT EXISTS `index_chats_pinnedAt` ON `chats` (`pinnedAt`)",
)
