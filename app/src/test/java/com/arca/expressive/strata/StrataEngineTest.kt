package com.arca.expressive.strata

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

class StrataEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `analyzeDirectory computes sorted immediateChildren largestFiles largestFolders and respects excludedScanPaths`() = runBlocking {
        val root = tempFolder.newFolder("analyze_root")
        val bigDir = File(root, "BigDir").apply { mkdir() }
        val bigSub = File(bigDir, "Nested").apply { mkdir() }
        File(bigSub, "movie.mp4").writeBytes(ByteArray(2000))
        File(bigDir, "archive.zip").writeBytes(ByteArray(500))

        val smallDir = File(root, "SmallDir").apply { mkdir() }
        File(smallDir, "note.kt").writeBytes(ByteArray(300))

        val rootDoc = File(root, "root_doc.pdf").apply { writeBytes(ByteArray(900)) }

        val excludedDir = File(root, "ExcludedDir").apply { mkdir() }
        File(excludedDir, "huge_excluded.bin").writeBytes(ByteArray(50_000))

        val trashDir = File(root, ".arca_trash").apply { mkdir() }
        File(trashDir, "trashed.bin").writeBytes(ByteArray(10_000))

        val engine = StrataEngine()
        val analysis = engine.analyzeDirectory(
            rootPath = root.absolutePath,
            excludedScanPaths = setOf(excludedDir.absolutePath)
        )

        assertEquals(3700L, analysis.totalBytes)
        assertEquals(4L, analysis.fileCount)
        assertEquals(3L, analysis.dirCount)
        assertEquals(2000L, analysis.mediaBytes)
        assertEquals(500L, analysis.archivesBytes)
        assertEquals(300L, analysis.codeBytes)
        assertEquals(900L, analysis.documentsBytes)

        // immediateChildren sorted by size descending: BigDir (2500), root_doc.pdf (900), SmallDir (300)
        assertEquals(listOf("BigDir", "root_doc.pdf", "SmallDir"), analysis.immediateChildren.map { it.name })
        assertEquals(listOf(2500L, 900L, 300L), analysis.immediateChildren.map { it.sizeBytes })

        // largestFiles sorted desc, excluding excludedDir and .arca_trash
        assertEquals(listOf("movie.mp4", "root_doc.pdf", "archive.zip", "note.kt"), analysis.largestFiles.map { it.name })

        // largestFolders excludes root itself and excludedDir
        assertFalse(analysis.largestFolders.any { it.path == root.absolutePath })
        assertEquals(listOf("BigDir", "Nested", "SmallDir"), analysis.largestFolders.map { it.name })
        assertEquals(listOf(2500L, 2000L, 300L), analysis.largestFolders.map { it.sizeBytes })
        assertFalse(analysis.largestFolders.any { it.path == excludedDir.absolutePath })
        assertFalse(analysis.largestFiles.any { it.name == "huge_excluded.bin" || it.name == "trashed.bin" })
    }

    @Test
    fun `scanReclaimables reports topmost empty folders temp junk apks stale and large files with safe auto-selection`() = runBlocking {
        val root = tempFolder.newFolder("reclaim_root")
        val now = 1_750_000_000_000L
        val oldTime = now - 120L * 24L * 3600L * 1000L
        val recentTime = now - 2L * 24L * 3600L * 1000L

        // 1. Topmost recursively-empty folder: only emptyTop should be reported, not nestedEmptyA/B
        val emptyTop = File(root, "empty_top").apply { mkdir() }
        val emptyMid = File(emptyTop, "empty_mid").apply { mkdir() }
        File(emptyMid, "empty_leaf").apply { mkdir() }

        // Mixed parent with 1 file + 1 empty child: only empty_child should be reported
        val mixedParent = File(root, "mixed_parent").apply { mkdir() }
        File(mixedParent, "keep.bin").apply {
            writeBytes(ByteArray(128))
            setLastModified(recentTime)
        }
        val emptyChild = File(mixedParent, "empty_child").apply { mkdir() }

        // Protected critical DCIM folder even if empty must NEVER be reported as empty folder
        File(root, "DCIM").apply { mkdir() }
        // Protected user folder with temp file inside must never be auto-selected
        val userProtected = File(root, "Vault").apply { mkdir() }
        val protectedTemp = File(userProtected, "debug.log").apply {
            writeText("keep log")
            setLastModified(recentTime)
        }

        // 2. Unprotected temp junk
        val tempFile = File(root, "crash.tmp").apply {
            writeText("junk")
            setLastModified(recentTime)
        }

        // 3. Stale APK
        val apkFile = File(root, "old_build.apk").apply {
            writeBytes(ByteArray(1024))
            setLastModified(oldTime)
        }

        // 4. Stale files (>= 64 KB & older than 90d): personal pdf vs non-personal bin
        val downloadDir = File(root, "Download").apply { mkdir() }
        val stalePersonalPdf = File(downloadDir, "passport.pdf").apply {
            writeBytes(ByteArray(70 * 1024))
            setLastModified(oldTime)
        }
        val staleBin = File(downloadDir, "dump_cache.dat").apply {
            writeBytes(ByteArray(70 * 1024))
            setLastModified(oldTime)
        }
        val tinyOldFile = File(downloadDir, "tiny.dat").apply {
            writeBytes(ByteArray(1024)) // < 64 KB should not trigger STALE_FILES
            setLastModified(oldTime)
        }

        // 5. Large file (>= 50 MB)
        val largeVideo = File(downloadDir, "vacation.mp4").apply {
            RandomAccessFile(this, "rw").use { it.setLength(52L * 1024L * 1024L) }
            setLastModified(recentTime)
        }

        val fakeApkClassifier = object : ApkClassifier {
            override fun classify(apkFile: File, nowMillis: Long): ApkInspectionInfo =
                ApkInspectionInfo(
                    classification = ApkClassification.ALREADY_INSTALLED_SAME_OR_OLDER,
                    reason = "Installed same version",
                    packageName = "com.example.old"
                )
        }

        val fakeCacheProvider = object : AppCacheProvider {
            override suspend fun measureCacheBytes(): Long = 4096L
            override suspend fun clearCache(): Int = 1
        }

        val engine = StrataEngine(
            apkClassifier = fakeApkClassifier,
            appCacheProvider = fakeCacheProvider
        )

        // Default: protected folders and files are skipped completely
        val skippedResult = engine.scanReclaimables(
            rootPath = root.absolutePath,
            staleDaysThreshold = 90,
            userProtectedPaths = setOf(userProtected.absolutePath),
            primaryRoot = root.absolutePath,
            nowMillis = now
        )
        assertFalse(
            "Protected folder temp item must be skipped by default",
            skippedResult.items.any { it.path == protectedTemp.absolutePath }
        )
        assertFalse(
            "Protected personal PDF must be skipped by default",
            skippedResult.items.any { it.path == stalePersonalPdf.absolutePath }
        )
        assertFalse(
            "Protected personal video must be skipped by default",
            skippedResult.items.any { it.path == largeVideo.absolutePath }
        )

        // Opt-in: when includeProtectedFolders = true, protected items are reported but NEVER auto-selected
        val result = engine.scanReclaimables(
            rootPath = root.absolutePath,
            staleDaysThreshold = 90,
            userProtectedPaths = setOf(userProtected.absolutePath),
            primaryRoot = root.absolutePath,
            includeProtectedFolders = true,
            nowMillis = now
        )

        assertEquals(4096L, result.appCacheBytes)

        val emptyItems = result.items.filter { it.category == StrataReclaimCategory.EMPTY_FOLDERS }
        assertEquals(setOf(emptyTop.absolutePath, emptyChild.absolutePath), emptyItems.map { it.path }.toSet())
        assertTrue(emptyItems.all { it.isAutoSelected })

        val tempItems = result.items.filter { it.category == StrataReclaimCategory.TEMP_JUNK }
        val freeTemp = tempItems.single { it.path == tempFile.absolutePath }
        val protTemp = tempItems.single { it.path == protectedTemp.absolutePath }
        assertTrue(freeTemp.isAutoSelected)
        assertFalse(freeTemp.isProtected)
        assertTrue(protTemp.isProtected)
        assertFalse("Protected folder temp item must not be auto-selected", protTemp.isAutoSelected)

        val apkItem = result.items.single { it.category == StrataReclaimCategory.STALE_APKS }
        assertEquals(apkFile.absolutePath, apkItem.path)
        assertEquals("Installed same version", apkItem.reason)
        assertFalse(apkItem.isAutoSelected)

        val staleItems = result.items.filter { it.category == StrataReclaimCategory.STALE_FILES }
        assertFalse(staleItems.any { it.path == tinyOldFile.absolutePath })
        val pdfItem = staleItems.single { it.path == stalePersonalPdf.absolutePath }
        val binItem = staleItems.single { it.path == staleBin.absolutePath }
        assertTrue("Personal PDF must be marked protected", pdfItem.isProtected)
        assertFalse(pdfItem.isAutoSelected)
        assertFalse(binItem.isProtected)
        assertFalse(binItem.isAutoSelected)

        val largeItem = result.items.single { it.category == StrataReclaimCategory.LARGE_FILES }
        assertEquals(largeVideo.absolutePath, largeItem.path)
        assertTrue("Personal MP4 must be marked protected", largeItem.isProtected)
        assertFalse(largeItem.isAutoSelected)
    }

    @Test
    fun `scanReclaimables app leftovers validates package regex excludes self and nomedia and guards empty installed list`() = runBlocking {
        val root = tempFolder.newFolder("leftovers_root")
        val dataDir = PathProtectionPolicy.normalizePath("${root.absolutePath}/Android/data")

        val candidates = listOf(
            StrataLeftoverCandidate("$dataDir/com.uninstalled.game", "com.uninstalled.game", 10_000L, 100L, requiresDirectRemoval = true),
            StrataLeftoverCandidate("$dataDir/com.installed.app", "com.installed.app", 20_000L, 100L),
            StrataLeftoverCandidate("$dataDir/com.arca.expressive", "com.arca.expressive", 5_000L, 100L),
            StrataLeftoverCandidate("$dataDir/.nomedia", ".nomedia", 0L, 100L),
            StrataLeftoverCandidate("$dataDir/NotAPackage", "NotAPackage", 1_000L, 100L),
            StrataLeftoverCandidate("$dataDir/bad..pkg", "bad..pkg", 1_000L, 100L)
        )

        val workingProvider = object : InstalledPackageProvider {
            override fun getInstalledPackages(): Set<String> = setOf("com.installed.app")
            override suspend fun listPackageDirs(parentDir: String): List<StrataLeftoverCandidate> =
                if (parentDir == dataDir) candidates else emptyList()
        }

        val result = StrataEngine(installedPackageProvider = workingProvider).scanReclaimables(
            rootPath = root.absolutePath,
            primaryRoot = root.absolutePath
        )

        val leftovers = result.items.filter { it.category == StrataReclaimCategory.APP_LEFTOVERS }
        assertEquals(listOf("com.uninstalled.game"), leftovers.map { it.name })
        assertTrue(leftovers.single().requiresDirectRemoval)
        assertFalse(leftovers.single().isAutoSelected)

        // Guard: empty installed packages list (query failure) must yield zero leftovers
        val failedQueryProvider = object : InstalledPackageProvider {
            override fun getInstalledPackages(): Set<String> = emptySet()
            override suspend fun listPackageDirs(parentDir: String): List<StrataLeftoverCandidate> = candidates
        }
        val emptyResult = StrataEngine(installedPackageProvider = failedQueryProvider).scanReclaimables(
            rootPath = root.absolutePath,
            primaryRoot = root.absolutePath
        )
        assertTrue(emptyResult.items.none { it.category == StrataReclaimCategory.APP_LEFTOVERS })
    }

    @Test
    fun `findDuplicates performs 3-stage detection and DuplicateKeepHelper preserves invariants`() = runBlocking {
        val root = tempFolder.newFolder("dup_root")
        val dcim = File(root, "DCIM").apply { mkdir() }
        val downloads = File(root, "Download").apply { mkdir() }
        val temp = File(root, "temp").apply { mkdir() }

        // Group A: 64 KB identical payload across 3 copies (one in protected DCIM, two in Download/temp)
        val payloadA = ByteArray(64 * 1024) { idx -> (idx % 251).toByte() }
        val aProt = File(dcim, "keep_in_dcim.bin").apply {
            writeBytes(payloadA)
            setLastModified(1_000L)
        }
        val aOld = File(downloads, "dup_old.bin").apply {
            writeBytes(payloadA)
            setLastModified(2_000L)
        }
        val aNew = File(temp, "dup_new_longer_name.bin").apply {
            writeBytes(payloadA)
            setLastModified(5_000L)
        }

        // Non-duplicate with identical size, identical 16KB head & 16KB tail, differing only in middle byte!
        val payloadB1 = ByteArray(64 * 1024) { 7 }
        val payloadB2 = payloadB1.copyOf().apply { this[32 * 1024] = 99 }
        File(downloads, "same_ends_1.bin").writeBytes(payloadB1)
        File(downloads, "same_ends_2.bin").writeBytes(payloadB2)

        // Too-small duplicate (< 1024 bytes) should be ignored
        File(downloads, "tiny1.bin").writeBytes(byteArrayOf(1, 2, 3))
        File(temp, "tiny2.bin").writeBytes(byteArrayOf(1, 2, 3))

        val engine = StrataEngine()
        val groups = engine.findDuplicates(
            rootPath = root.absolutePath,
            minSizeBytes = 1024L,
            primaryRoot = root.absolutePath
        )

        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals(64L * 1024L, group.fileSize)
        assertEquals(3, group.entries.size)
        assertEquals(2L * 64L * 1024L, group.reclaimableBytes)

        // KEEP_NEWEST: aNew is kept, aOld is selected, aProt is protected so NEVER selected
        val newestSel = DuplicateKeepHelper.selectForDeletion(
            groups = groups,
            strategy = DuplicateKeepStrategy.KEEP_NEWEST,
            primaryRoot = root.absolutePath
        )
        assertEquals(setOf(aOld.absolutePath), newestSel)

        // KEEP_OLDEST: aProt is oldest & protected; both aOld and aNew are unprotected so selected
        val oldestSel = DuplicateKeepHelper.selectForDeletion(
            groups = groups,
            strategy = DuplicateKeepStrategy.KEEP_OLDEST,
            primaryRoot = root.absolutePath
        )
        assertEquals(setOf(aOld.absolutePath, aNew.absolutePath), oldestSel)

        // KEEP_IN_PRIMARY_FOLDER: both DCIM and Download are primary folders;
        // aOld (2_000L) is newer than aProt (1_000L) so aOld is picked as keeper,
        // aProt is protected (never selected), leaving only aNew selected.
        val primarySel = DuplicateKeepHelper.selectForDeletion(
            groups = groups,
            strategy = DuplicateKeepStrategy.KEEP_IN_PRIMARY_FOLDER,
            primaryRoot = root.absolutePath
        )
        assertEquals(setOf(aNew.absolutePath), primarySel)

        // KEEP_SHORTEST_PATH on pure unprotected synthetic group always leaves at least 1 copy
        val synthGroup = StrataDuplicateGroup(
            sha256 = "abc",
            fileSize = 2048L,
            entries = listOf(
                StrataDuplicateEntry("/root/a.bin", "a.bin", "/root", 100L, isProtected = false),
                StrataDuplicateEntry("/root/sub/longer.bin", "longer.bin", "/root/sub", 200L, isProtected = false)
            )
        )
        val shortestSel = DuplicateKeepHelper.selectForDeletion(
            groups = listOf(synthGroup),
            strategy = DuplicateKeepStrategy.KEEP_SHORTEST_PATH
        )
        assertEquals(setOf("/root/sub/longer.bin"), shortestSel)

        // If ALL copies are protected, zero copies are selected for deletion
        val allProtectedGroup = StrataDuplicateGroup(
            sha256 = "def",
            fileSize = 2048L,
            entries = listOf(
                StrataDuplicateEntry("/root/v1.bin", "v1.bin", "/root", 100L, isProtected = true),
                StrataDuplicateEntry("/root/v2.bin", "v2.bin", "/root", 200L, isProtected = true)
            )
        )
        val noneSel = DuplicateKeepHelper.selectForDeletion(
            groups = listOf(allProtectedGroup),
            strategy = DuplicateKeepStrategy.KEEP_NEWEST
        )
        assertTrue(noneSel.isEmpty())
    }

    @Test
    fun `scanReclaimables does not report or auto-select unprotected parent containing only protected empty folder`() = runBlocking {
        val root = tempFolder.newFolder("prot_parent_root")
        val workDir = File(root, "Work").apply { mkdir() }
        val protectedVault = File(workDir, "Vault").apply { mkdir() }

        val result = StrataEngine().scanReclaimables(
            rootPath = root.absolutePath,
            userProtectedPaths = setOf(protectedVault.absolutePath),
            primaryRoot = root.absolutePath
        )

        val emptyFolders = result.items.filter { it.category == StrataReclaimCategory.EMPTY_FOLDERS }
        assertFalse(
            "Unprotected parent Work/ containing only protected Vault/ must not be reported as empty",
            emptyFolders.any { it.path == workDir.absolutePath || it.path == protectedVault.absolutePath }
        )
    }
}
