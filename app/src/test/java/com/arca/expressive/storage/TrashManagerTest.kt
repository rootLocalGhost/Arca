package com.arca.expressive.storage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrashManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `movePathsToTrash moves files and directories to trash and listItems returns them`() = runBlocking {
        val workspace = tempFolder.newFolder("ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val srcFile = File(workspace, "notes.txt").apply { writeText("important notes") }
        val srcDir = File(workspace, "old_folder").apply { mkdir() }
        File(srcDir, "inner.bin").writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        val missingPath = File(workspace, "missing.txt").absolutePath

        val report = manager.movePathsToTrash(listOf(srcFile.absolutePath, srcDir.absolutePath, missingPath))

        assertEquals(2, report.movedCount)
        assertEquals(listOf(srcFile.absolutePath, srcDir.absolutePath), report.movedPaths)
        assertEquals(listOf(missingPath), report.failedPaths)

        assertFalse(srcFile.exists())
        assertFalse(srcDir.exists())

        val entries = manager.listItems()
        assertEquals(2, entries.size)
        val fileEntry = entries.single { !it.isDirectory }
        val dirEntry = entries.single { it.isDirectory }
        assertEquals("notes.txt", fileEntry.displayName)
        assertEquals(srcFile.absolutePath, fileEntry.originalPath)
        assertEquals("important notes".length.toLong(), fileEntry.sizeBytes)
        assertEquals("old_folder", dirEntry.displayName)
        assertEquals(5L, dirEntry.sizeBytes)
    }

    @Test
    fun `restore puts items back to original path or unique sibling on collision`() = runBlocking {
        val workspace = tempFolder.newFolder("restore_ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val original = File(workspace, "report.txt").apply { writeText("original body") }
        manager.movePathsToTrash(listOf(original.absolutePath))
        assertFalse(original.exists())

        val entry = manager.listItems().single()
        assertTrue(manager.restore(entry))
        assertTrue(original.exists())
        assertEquals("original body", original.readText())
        assertTrue(manager.listItems().isEmpty())

        // Collision restore: trash again, create conflicting file, then restore
        manager.movePathsToTrash(listOf(original.absolutePath))
        original.writeText("new occupant")
        val entry2 = manager.listItems().single()
        assertTrue(manager.restore(entry2))

        assertEquals("new occupant", original.readText())
        val renamedRestored = File(workspace, "report (1).txt")
        assertTrue(renamedRestored.exists())
        assertEquals("original body", renamedRestored.readText())
    }

    @Test
    fun `deletePermanently and emptyTrash remove items and index entries`() = runBlocking {
        val workspace = tempFolder.newFolder("empty_ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val f1 = File(workspace, "a.txt").apply { writeText("a") }
        val f2 = File(workspace, "b.txt").apply { writeText("b") }
        val f3 = File(workspace, "c.txt").apply { writeText("c") }
        manager.movePathsToTrash(listOf(f1.absolutePath, f2.absolutePath, f3.absolutePath))

        val initial = manager.listItems()
        assertEquals(3, initial.size)

        val target = initial.first { it.displayName == "a.txt" }
        assertTrue(manager.deletePermanently(target))
        assertFalse(File(trashDir, target.trashName).exists())
        assertEquals(2, manager.listItems().size)

        val emptied = manager.emptyTrash()
        assertEquals(2, emptied)
        assertTrue(manager.listItems().isEmpty())
    }

    @Test
    fun `guard rejects trashing arca_trash itself or items already inside arca_trash`() = runBlocking {
        val workspace = tempFolder.newFolder("guard_ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val victim = File(workspace, "victim.txt").apply { writeText("data") }
        manager.movePathsToTrash(listOf(victim.absolutePath))
        val trashedFile = File(trashDir, manager.listItems().single().trashName)
        val indexJson = File(trashDir, "trash_index.json")

        val report = manager.movePathsToTrash(
            listOf(
                trashDir.absolutePath,
                trashedFile.absolutePath,
                indexJson.absolutePath
            )
        )

        assertEquals(0, report.movedCount)
        assertEquals(3, report.failedPaths.size)
        assertTrue(trashDir.exists())
        assertTrue(trashedFile.exists())
        assertTrue(indexJson.exists())
        assertEquals(1, manager.listItems().size)
    }

    @Test
    fun `trash_index json persists special characters across TrashManager instances`() = runBlocking {
        val workspace = tempFolder.newFolder("persist_ws")
        val trashDir = File(workspace, ".arca_trash")
        val subFolder = File(workspace, "sub dir [2025] 'special'").apply { mkdirs() }
        // Avoid characters invalid on Windows filenames (< > : " / \ | ? *) while exercising spaces, brackets, quotes, unicode
        val specialName = "résumé 'draft' [1] & notes.txt"
        val specialFile = File(subFolder, specialName).apply { writeText("hello") }

        val writer = TrashManager { trashDir }
        val report = writer.movePathsToTrash(listOf(specialFile.absolutePath))
        assertEquals(1, report.movedCount)

        // New TrashManager instance reads persisted trash_index.json
        val reader = TrashManager { trashDir }
        val listed = reader.listItems()
        assertEquals(1, listed.size)
        val entry = listed.single()
        assertEquals(specialName, entry.displayName)
        assertEquals(specialFile.absolutePath, entry.originalPath)
        assertEquals(5L, entry.sizeBytes)

        assertTrue(reader.restore(entry))
        assertTrue(specialFile.exists())
        assertEquals("hello", specialFile.readText())
    }

    @Test
    fun `moveToTrash skips non-POSIX StorageNode entries`() = runBlocking {
        val workspace = tempFolder.newFolder("node_ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val posixFile = File(workspace, "ok.txt").apply { writeText("ok") }
        val posixNode = StorageNode(
            id = posixFile.absolutePath,
            name = posixFile.name,
            path = posixFile.absolutePath,
            isDirectory = false,
            size = 2L,
            lastModifiedMillis = posixFile.lastModified(),
            backend = BackendKind.POSIX
        )
        val virtualNode = StorageNode(
            id = "arc:/tmp/a.zip::inside.txt",
            name = "inside.txt",
            path = "/tmp/a.zip/inside.txt",
            isDirectory = false,
            size = 10L,
            lastModifiedMillis = 0L,
            backend = BackendKind.ARCHIVE_VIRTUAL
        )

        val count = manager.moveToTrash(listOf(posixNode, virtualNode))
        assertEquals(1, count)
        assertFalse(posixFile.exists())
        assertEquals(1, manager.listItems().size)
    }

    @Test
    fun `guard refuses to trash ancestor directory of arca_trash without deleting or corrupting trash`() = runBlocking {
        val workspace = tempFolder.newFolder("ancestor_guard_ws")
        val trashDir = File(workspace, ".arca_trash")
        val manager = TrashManager { trashDir }

        val victim = File(workspace, "victim.txt").apply { writeText("keep safe in trash") }
        val initialReport = manager.movePathsToTrash(listOf(victim.absolutePath))
        assertEquals(1, initialReport.movedCount)

        val report = manager.movePathsToTrash(listOf(workspace.absolutePath))
        assertEquals(0, report.movedCount)
        assertEquals(listOf(workspace.absolutePath), report.failedPaths)
        assertTrue(workspace.exists())
        assertTrue(trashDir.exists())
        assertTrue(File(trashDir, "trash_index.json").exists())
        assertEquals(1, manager.listItems().size)
    }
}
