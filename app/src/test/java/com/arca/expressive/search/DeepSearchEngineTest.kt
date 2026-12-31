package com.arca.expressive.search

import com.arca.expressive.storage.BackendKind
import com.arca.expressive.ui.model.SearchFileType
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DeepSearchEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `deep traversal exceeds 15 nested directories and 4000 files without truncation`() = runBlocking {
        val root = tempFolder.newFolder("deep_root")

        // Create 20 nested levels with a target file at depth 20
        var current = root
        for (depth in 1..20) {
            current = File(current, "level_$depth").apply { mkdir() }
        }
        val deepTarget = File(current, "needle_abyss_report.txt").apply {
            writeText("deep")
        }

        // Create 4100 files across 41 buckets to verify no 4000-item truncation cap
        val bulkRoot = File(root, "bulk").apply { mkdir() }
        for (bucket in 0 until 41) {
            val dir = File(bulkRoot, "b_$bucket").apply { mkdir() }
            for (idx in 0 until 100) {
                File(dir, "item_${bucket}_$idx.txt").createNewFile()
            }
        }

        val engine = DeepSearchEngine()
        val batches = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "item_",
                recursive = true,
                includeHidden = true,
                searchInArchives = false
            )
        ).toList()

        val finalBatch = batches.last()
        assertTrue(finalBatch.isComplete)
        assertTrue("Expected >= 4100 scanned files, got ${finalBatch.scannedFiles}", finalBatch.scannedFiles >= 4101)
        assertEquals(4100, finalBatch.hits.size)

        // Now search specifically for the depth-20 file with a typo
        val deepBatches = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "nedle_abyss",
                recursive = true,
                includeHidden = true,
                searchInArchives = false
            )
        ).toList()
        val deepFinal = deepBatches.last()
        assertTrue(deepFinal.isComplete)
        assertTrue(deepFinal.hits.any { it.node.path == deepTarget.absolutePath })
    }

    @Test
    fun `hidden dot files and dot directories are traversed when includeHidden is true and skipped when false`() = runBlocking {
        val root = tempFolder.newFolder("hidden_root")
        val hiddenDir = File(root, ".config_cache").apply { mkdir() }
        val hiddenNested = File(hiddenDir, "nested").apply { mkdir() }
        val hiddenConfig = File(hiddenNested, ".secret_env.json").apply { writeText("{}") }
        val visibleFile = File(root, "visible_env.json").apply { writeText("{}") }

        val engine = DeepSearchEngine()

        val withHidden = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "env",
                includeHidden = true,
                searchInArchives = false
            )
        ).toList().last()

        val hitPathsWithHidden = withHidden.hits.map { it.node.path }.toSet()
        assertTrue(hiddenConfig.absolutePath in hitPathsWithHidden)
        assertTrue(visibleFile.absolutePath in hitPathsWithHidden)
        assertTrue(withHidden.hits.first { it.node.path == hiddenConfig.absolutePath }.node.isHidden)

        val withoutHidden = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "env",
                includeHidden = false,
                searchInArchives = false
            )
        ).toList().last()

        val hitPathsWithoutHidden = withoutHidden.hits.map { it.node.path }.toSet()
        assertFalse(hiddenConfig.absolutePath in hitPathsWithoutHidden)
        assertTrue(visibleFile.absolutePath in hitPathsWithoutHidden)
    }

    @Test
    fun `symlinks and symlink cycles are skipped safely`() = runBlocking {
        val root = tempFolder.newFolder("symlink_root")
        val realDir = File(root, "real_dir").apply { mkdir() }
        val realFile = File(realDir, "real_target.txt").apply { writeText("ok") }
        val symlinkDir = File(realDir, "loop_back")
        val symlinkFile = File(root, "alias_target.txt")

        val symlinkResult = runCatching {
            Files.createSymbolicLink(symlinkDir.toPath(), root.toPath())
            Files.createSymbolicLink(symlinkFile.toPath(), realFile.toPath())
        }
        Assume.assumeNoException(
            "OS user lacks permission to create symbolic links on this host",
            symlinkResult.exceptionOrNull()
        )

        val engine = DeepSearchEngine()
        val finalBatch = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "target",
                recursive = true,
                searchInArchives = false
            )
        ).toList().last()

        assertTrue(finalBatch.isComplete)
        val hitPaths = finalBatch.hits.map { it.node.path }
        assertEquals(listOf(realFile.absolutePath), hitPaths)
    }

    @Test
    fun `real zip archive entries are searched with ARCHIVE_VIRTUAL nodes and unique ids`() = runBlocking {
        val root = tempFolder.newFolder("zip_search_root")
        val zipFile = File(root, "bundle.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("docs/"))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("docs/annual_report_2025.pdf"))
            zos.write(byteArrayOf(1, 2, 3, 4))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("docs/quarterly_report.pdf"))
            zos.write(byteArrayOf(5, 6, 7))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry(".hidden/readme.md"))
            zos.write("hi".toByteArray())
            zos.closeEntry()
        }

        val engine = DeepSearchEngine(archiveEntryProvider = ZipArchiveEntryProvider())

        // Typo query matching inside the zip archive
        val hits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "reprot",
                searchInArchives = true
            )
        ).toList().last().hits

        assertEquals(2, hits.size)
        val ids = hits.map { it.node.id }.toSet()
        assertEquals("Each archive entry must have a unique id", 2, ids.size)

        val first = hits.first().node
        assertEquals(BackendKind.ARCHIVE_VIRTUAL, first.backend)
        assertEquals(zipFile.absolutePath, first.archiveContainerPath)
        assertNotNull(first.archiveInternalPath)
        assertTrue(first.id.startsWith("arc:${zipFile.absolutePath}::"))

        // Verify searchInArchives = false excludes archive entries
        val noArchiveHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "reprot",
                searchInArchives = false
            )
        ).toList().last().hits
        assertTrue(noArchiveHits.isEmpty())

        // Verify hidden dot entry inside zip obeys includeHidden flag
        val hiddenExcluded = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "readme",
                includeHidden = false,
                searchInArchives = true
            )
        ).toList().last().hits
        assertTrue(hiddenExcluded.isEmpty())
    }

    @Test
    fun `fake ArchiveEntryProvider simulates 7z and tar archives with metadata and filtering`() = runBlocking {
        val root = tempFolder.newFolder("multi_arc_root")
        val sevenZ = File(root, "backup.7z").apply { writeBytes(byteArrayOf(0x37, 0x7A)) }
        val tarFile = File(root, "sources.tar.gz").apply { writeBytes(byteArrayOf(0x1F, 0x8B.toByte())) }

        val fakeProvider = object : ArchiveEntryProvider {
            override fun listEntries(archiveFile: File): List<SearchArchiveEntry> {
                return when (archiveFile.name) {
                    "backup.7z" -> listOf(
                        SearchArchiveEntry(
                            path = "finance/invoice_march.pdf",
                            name = "invoice_march.pdf",
                            isDir = false,
                            size = 2048L,
                            compressedSize = 1024L,
                            crc32 = 0x1234ABCDL,
                            modifiedSeconds = 1_700_000_000L,
                            isEncrypted = true,
                            method = "LZMA2"
                        )
                    )
                    "sources.tar.gz" -> listOf(
                        SearchArchiveEntry(
                            path = "src/Main.kt",
                            name = "Main.kt",
                            isDir = false,
                            size = 512L,
                            compressedSize = 256L,
                            crc32 = 0xCAFEBABEL,
                            modifiedSeconds = 1_700_000_100L,
                            isEncrypted = false,
                            method = "TAR+GZIP"
                        )
                    )
                    else -> emptyList()
                }
            }
        }

        val engine = DeepSearchEngine(archiveEntryProvider = fakeProvider)

        val invHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "invocie",
                fileType = SearchFileType.DOCUMENTS,
                searchInArchives = true
            )
        ).toList().last().hits

        assertEquals(1, invHits.size)
        val node = invHits.single().node
        assertEquals(BackendKind.ARCHIVE_VIRTUAL, node.backend)
        assertEquals(sevenZ.absolutePath, node.archiveContainerPath)
        assertEquals("finance/invoice_march.pdf", node.archiveInternalPath)
        assertEquals("arc:${sevenZ.absolutePath}::finance/invoice_march.pdf", node.id)
        assertTrue(node.isEncrypted)
        assertEquals("LZMA2", node.compressionMethod)
        assertEquals(2048L, node.size)

        val codeHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "main",
                fileType = SearchFileType.CODE,
                searchInArchives = true
            )
        ).toList().last().hits
        assertEquals(1, codeHits.size)
        assertEquals(tarFile.absolutePath, codeHits.single().node.archiveContainerPath)
    }

    @Test
    fun `fileType filtering and relevance score sorting are applied in final batch`() = runBlocking {
        val root = tempFolder.newFolder("filter_sort_root")
        val sub = File(root, "docs_folder").apply { mkdir() }
        val exact = File(root, "report.pdf").apply { writeText("pdf") }
        val prefix = File(root, "report_summary.pdf").apply { writeText("pdf") }
        val subMatch = File(sub, "annual_report.pdf").apply { writeText("pdf") }
        val nonDoc = File(root, "report.png").apply { writeText("png") }
        val apk = File(root, "installer.apk").apply { writeText("apk") }

        val engine = DeepSearchEngine(archiveEntryProvider = ZipArchiveEntryProvider())

        val docFinal = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "report",
                fileType = SearchFileType.DOCUMENTS,
                searchInArchives = false
            )
        ).toList().last()

        assertTrue(docFinal.isComplete)
        val docPaths = docFinal.hits.map { it.node.path }
        assertFalse(nonDoc.absolutePath in docPaths)
        assertFalse(apk.absolutePath in docPaths)
        assertFalse(sub.absolutePath in docPaths)
        assertEquals(listOf(exact.absolutePath, prefix.absolutePath, subMatch.absolutePath), docPaths)

        // Scores strictly non-increasing
        for (i in 0 until docFinal.hits.lastIndex) {
            assertTrue(docFinal.hits[i].score >= docFinal.hits[i + 1].score)
        }

        val apkHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "",
                fileType = SearchFileType.APKS,
                searchInArchives = false
            )
        ).toList().last().hits
        assertEquals(listOf(apk.absolutePath), apkHits.map { it.node.path })

        val folderHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "docs",
                fileType = SearchFileType.FOLDERS,
                searchInArchives = false
            )
        ).toList().last().hits
        assertEquals(listOf(sub.absolutePath), folderHits.map { it.node.path })
    }

    @Test
    fun `non recursive and missing root paths behave gracefully`() = runBlocking {
        val root = tempFolder.newFolder("nonrec_root")
        val topFile = File(root, "alpha.txt").apply { writeText("1") }
        val subDir = File(root, "sub").apply { mkdir() }
        File(subDir, "alpha_nested.txt").apply { writeText("2") }

        val engine = DeepSearchEngine()
        val nonRecHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "alpha",
                recursive = false,
                searchInArchives = false
            )
        ).toList().last().hits
        assertEquals(listOf(topFile.absolutePath), nonRecHits.map { it.node.path })

        val missingBatches = engine.search(
            DeepSearchQuery(
                rootPath = File(root, "does_not_exist").absolutePath,
                query = "alpha"
            )
        ).toList()
        assertEquals(1, missingBatches.size)
        assertTrue(missingBatches.single().isComplete)
        assertTrue(missingBatches.single().hits.isEmpty())
    }

    @Test
    fun `duplicate archive entry paths are deduplicated with unique StorageNode ids`() = runBlocking {
        val root = tempFolder.newFolder("dup_arc_entries_root")
        val archiveFile = File(root, "dups.7z").apply { writeBytes(byteArrayOf(0x37, 0x7A)) }

        val duplicateProvider = object : ArchiveEntryProvider {
            override fun listEntries(archiveFile: File): List<SearchArchiveEntry> = listOf(
                SearchArchiveEntry(
                    path = "docs/",
                    name = "docs",
                    isDir = true,
                    size = 0L,
                    compressedSize = 0L,
                    crc32 = 0L,
                    modifiedSeconds = 1_700_000_000L,
                    isEncrypted = false,
                    method = "LZMA2"
                ),
                SearchArchiveEntry(
                    path = "docs",
                    name = "docs",
                    isDir = true,
                    size = 0L,
                    compressedSize = 0L,
                    crc32 = 0L,
                    modifiedSeconds = 1_700_000_000L,
                    isEncrypted = false,
                    method = "LZMA2"
                ),
                SearchArchiveEntry(
                    path = "docs/file.txt",
                    name = "file.txt",
                    isDir = false,
                    size = 100L,
                    compressedSize = 50L,
                    crc32 = 123L,
                    modifiedSeconds = 1_700_000_000L,
                    isEncrypted = false,
                    method = "LZMA2"
                ),
                SearchArchiveEntry(
                    path = "docs/file.txt",
                    name = "file.txt",
                    isDir = false,
                    size = 100L,
                    compressedSize = 50L,
                    crc32 = 123L,
                    modifiedSeconds = 1_700_000_000L,
                    isEncrypted = false,
                    method = "LZMA2"
                )
            )
        }

        val engine = DeepSearchEngine(archiveEntryProvider = duplicateProvider)
        val fileHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "file.txt",
                searchInArchives = true
            )
        ).toList().last().hits

        assertEquals(1, fileHits.size)
        assertEquals("arc:${archiveFile.absolutePath}::docs/file.txt", fileHits.single().node.id)

        val dirHits = engine.search(
            DeepSearchQuery(
                rootPath = root.absolutePath,
                query = "docs",
                searchInArchives = true
            )
        ).toList().last().hits

        val ids = dirHits.map { it.node.id }
        assertEquals("All emitted hits must have unique StorageNode ids", ids.distinct().size, ids.size)
        assertEquals(1, dirHits.count { it.node.archiveInternalPath == "docs" })
    }
}
