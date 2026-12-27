package dev.omma.md3agent.data.db

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the 12 -> 13 migration: the SQL must stay purely additive, and the
 * exported Room schema 13 must differ from 12 only by the pinnedAt column and
 * its index. (No room-testing artifact is available offline, so the schema
 * diff + SQL shape is what can be verified on the host; the androidTest
 * counterpart exercises the real database on a device.)
 */
class PinnedChatsMigrationTest {
    @Test
    fun `migration sql is additive only`() {
        assertEquals(2, PINNED_CHATS_MIGRATION_SQL.size)
        for (sql in PINNED_CHATS_MIGRATION_SQL) {
            val upper = sql.uppercase()
            assertTrue(sql, upper.startsWith("ALTER TABLE") || upper.startsWith("CREATE INDEX"))
            assertTrue(sql, !upper.contains("DROP") && !upper.contains("DELETE") && !upper.contains("UPDATE"))
        }
        assertTrue(PINNED_CHATS_MIGRATION_SQL[0].contains("ADD COLUMN `pinnedAt` INTEGER"))
        assertTrue(PINNED_CHATS_MIGRATION_SQL[1].contains("index_chats_pinnedAt"))
    }

    @Test
    fun `schema 13 adds only pinnedAt and its index over schema 12`() {
        val before = entities(12)
        val after = entities(13)
        assertEquals(before.keys, after.keys)
        for ((table, oldEntity) in before) {
            val newEntity = after.getValue(table)
            if (table != "chats") {
                assertEquals("table $table must not change", oldEntity, newEntity)
                continue
            }
            val oldFields = oldEntity["fields"]!!.jsonArray.map { it.jsonObject["fieldPath"]!!.jsonPrimitive.content }
            val newFields = newEntity["fields"]!!.jsonArray
            assertEquals(oldFields + "pinnedAt", newFields.map { it.jsonObject["fieldPath"]!!.jsonPrimitive.content })
            val pinned = newFields.last().jsonObject
            assertEquals("pinnedAt", pinned["columnName"]!!.jsonPrimitive.content)
            assertEquals("INTEGER", pinned["affinity"]!!.jsonPrimitive.content)
            assertEquals("false", pinned["notNull"]?.jsonPrimitive?.content ?: "false")
            val oldIndices = oldEntity["indices"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }
            val newIndices = newEntity["indices"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content }
            assertEquals(oldIndices + "index_chats_pinnedAt", newIndices)
            assertEquals(oldEntity["primaryKey"], newEntity["primaryKey"])
            assertEquals(oldEntity["foreignKeys"], newEntity["foreignKeys"])
        }
    }

    private fun entities(version: Int): Map<String, JsonObject> {
        val relative = "schemas/dev.omma.md3agent.data.db.AppDatabase/$version.json"
        val file = listOf(File(relative), File("app/$relative")).firstOrNull { it.isFile }
            ?: error("schema $version.json not found (working dir ${File(".").absolutePath})")
        val root = Json.parseToJsonElement(file.readText()).jsonObject
        assertEquals(version, root["database"]!!.jsonObject["version"]!!.jsonPrimitive.content.toInt())
        return root["database"]!!.jsonObject["entities"]!!.jsonArray
            .map { it.jsonObject }
            .associateBy { it["tableName"]!!.jsonPrimitive.content }
    }
}
