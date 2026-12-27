package dev.omma.md3agent.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 11 -> 12: chat projects. New `projects` and `project_files` tables plus a
 * nullable `chats.projectId` (FK SET NULL, so deleting a project keeps its
 * chats). Written by hand instead of AutoMigration because the new column
 * carries a foreign key, which auto-migration does not reliably emit for
 * ALTER TABLE ADD COLUMN; the SQL below matches the entity schema exactly
 * (column order, types, FK actions, index names) so Room validation passes.
 */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `projects` (" +
                "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `instructions` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "`iconKey` TEXT, `colorKey` TEXT, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `project_files` (" +
                "`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_files_projectId` ON `project_files` (`projectId`)")
        db.execSQL(
            "ALTER TABLE `chats` ADD COLUMN `projectId` TEXT " +
                "REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chats_projectId` ON `chats` (`projectId`)")
    }
}
