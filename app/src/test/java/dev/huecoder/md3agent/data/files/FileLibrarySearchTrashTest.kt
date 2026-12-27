package dev.omma.md3agent.data.files

import android.content.ContentResolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileLibrarySearchTrashTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val uploads by lazy { temp.newFolder("uploads") }
    private val workspace by lazy { temp.newFolder("workspace") }
    private val trash by lazy { temp.newFolder("trash") }
    private var now = 1_000_000L

    private val library by lazy {
        FileLibrary(
            object : ContentResolver(null) {},
            uploads,
            workspace,
            sentFiles = { emptyList() },
            trashDir = trash,
            clock = { now },
        ) { name -> if (name.endsWith(".png")) "image/png" else "text/plain" }
    }

    private fun File.withText(text: String) = apply { parentFile?.mkdirs(); writeText(text) }

    @Test
    fun `search finds by name and by text content across both roots`() = runTest {
        File(uploads, "cat.txt").withText("just text")
        File(workspace, "notes/deep.md").withText("a cat and a dog live here")
        File(workspace, "pic.png").withText("cat")
        File(uploads, ".hidden/secret.txt").withText("cat")

        val hits = library.search("cat")

        val names = hits.map { it.entry.name }
        assertTrue("cat.txt" in names)
        assertTrue("deep.md" in names)
        assertFalse("pic.png" in names)
        assertFalse("secret.txt" in names)
        // Name match first, content match carries a snippet.
        assertEquals("cat.txt", names.first())
        val contentHit = hits.first { it.entry.name == "deep.md" }
        assertTrue(contentHit.snippet!!.contains("cat"))
        assertEquals(listOf("notes"), contentHit.location.segments)
        assertEquals(LibraryRoot.AGENT, contentHit.location.root)
    }

    @Test
    fun `delete moves to trash and restore brings it back`() = runTest {
        val file = File(uploads, "a.txt").withText("hello")
        val folder = File(uploads, "dir").apply { mkdirs() }
        File(folder, "b.txt").withText("world")
        val location = LibraryLocation(LibraryRoot.MINE)

        val deleted = library.delete(location, library.list(location))!!

        assertFalse(file.exists())
        assertFalse(folder.exists())
        assertEquals(2, deleted.count)

        library.restore(deleted)

        assertEquals("hello", file.readText())
        assertEquals("world", File(folder, "b.txt").readText())
    }

    @Test
    fun `old trash batches are purged on the next delete`() = runTest {
        val old = File(uploads, "old.txt").withText("old")
        val location = LibraryLocation(LibraryRoot.MINE)
        library.delete(location, library.list(location))
        assertTrue(trash.listFiles()!!.isNotEmpty())

        now += 8L * 24 * 60 * 60 * 1000
        File(uploads, "new.txt").withText("new")
        library.delete(location, library.list(location))

        val batches = trash.listFiles()!!.filter { it.isDirectory }
        assertEquals(1, batches.size)
        assertFalse(old.exists())
    }
}
