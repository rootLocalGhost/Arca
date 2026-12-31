package com.arca.expressive.strata

import com.arca.expressive.storage.StorageNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import java.util.PriorityQueue

class StrataEngine(
    private val apkClassifier: ApkClassifier = DefaultApkClassifier(),
    private val installedPackageProvider: InstalledPackageProvider? = null,
    private val appCacheProvider: AppCacheProvider? = null
) {

    private class DirAnalysisFrame(
        val dir: File,
        val depth: Int,
        val children: List<File>
    ) {
        var index: Int = 0
        var totalBytes: Long = 0L
        var fileCount: Long = 0L
        var dirCount: Long = 0L
    }

    private class EmptyDirResult(
        val dir: File,
        val recursivelyEmpty: Boolean
    )

    private class ReclaimDirFrame(
        val dir: File,
        val depth: Int,
        val children: List<File>?,
        var recursivelyEmpty: Boolean
    ) {
        var index: Int = 0
        val childDirResults = ArrayList<EmptyDirResult>()
    }

    suspend fun analyzeDirectory(
        rootPath: String,
        excludedScanPaths: Set<String> = emptySet(),
        primaryRoot: String = rootPath
    ): StrataFolderAnalysis = withContext(Dispatchers.IO) {
        val rootDir = File(rootPath)
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead() || isSymlink(rootDir)) {
            return@withContext emptyAnalysis(rootPath)
        }
        if (PathProtectionPolicy.isExcluded(rootDir.absolutePath, excludedScanPaths)) {
            return@withContext emptyAnalysis(rootPath)
        }

        val visitedCanon = HashSet<String>()
        visitedCanon.add(canonicalOrAbsolute(rootDir))

        var archivesBytes = 0L
        var mediaBytes = 0L
        var apksBytes = 0L
        var documentsBytes = 0L
        var codeBytes = 0L
        var otherBytes = 0L

        val immediateChildren = ArrayList<StrataDrillItem>()
        val minBySize = Comparator<StrataDrillItem> { a, b -> a.sizeBytes.compareTo(b.sizeBytes) }
        val largestFilesHeap = PriorityQueue(TOP_ITEMS_LIMIT + 1, minBySize)
        val largestFoldersHeap = PriorityQueue(TOP_ITEMS_LIMIT + 1, minBySize)

        val stack = ArrayDeque<DirAnalysisFrame>()
        stack.addLast(
            DirAnalysisFrame(
                dir = rootDir,
                depth = 0,
                children = rootDir.listFiles()?.toList() ?: emptyList()
            )
        )

        var rootSummaryBytes = 0L
        var rootSummaryFiles = 0L
        var rootSummaryDirs = 0L

        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val frame = stack.last()

            if (frame.index < frame.children.size) {
                val child = frame.children[frame.index++]
                if (isSymlink(child)) continue

                val childPath = child.absolutePath
                if (PathProtectionPolicy.isExcluded(childPath, excludedScanPaths)) continue

                if (child.isDirectory) {
                    val canon = canonicalOrAbsolute(child)
                    if (visitedCanon.add(canon)) {
                        val subChildren = child.listFiles()?.toList() ?: emptyList()
                        stack.addLast(
                            DirAnalysisFrame(
                                dir = child,
                                depth = frame.depth + 1,
                                children = subChildren
                            )
                        )
                    }
                } else {
                    val size = child.length().coerceAtLeast(0L)
                    val mod = child.lastModified()
                    frame.totalBytes += size
                    frame.fileCount += 1L

                    when (classifyCategory(child.name)) {
                        FileCategoryBucket.APK -> apksBytes += size
                        FileCategoryBucket.ARCHIVE -> archivesBytes += size
                        FileCategoryBucket.MEDIA -> mediaBytes += size
                        FileCategoryBucket.DOCUMENT -> documentsBytes += size
                        FileCategoryBucket.CODE -> codeBytes += size
                        FileCategoryBucket.OTHER -> otherBytes += size
                    }

                    val fileItem = StrataDrillItem(
                        path = childPath,
                        name = child.name,
                        sizeBytes = size,
                        isDirectory = false,
                        fileCount = 0L,
                        dirCount = 0L,
                        lastModifiedMillis = mod
                    )
                    offerTopK(largestFilesHeap, fileItem, TOP_ITEMS_LIMIT)
                    if (frame.depth == 0) {
                        immediateChildren.add(fileItem)
                    }
                }
            } else {
                stack.removeLast()
                if (stack.isNotEmpty()) {
                    val parent = stack.last()
                    parent.totalBytes += frame.totalBytes
                    parent.fileCount += frame.fileCount
                    parent.dirCount += frame.dirCount + 1L
                } else {
                    rootSummaryBytes = frame.totalBytes
                    rootSummaryFiles = frame.fileCount
                    rootSummaryDirs = frame.dirCount
                }

                if (frame.depth >= 1) {
                    val dirItem = StrataDrillItem(
                        path = frame.dir.absolutePath,
                        name = frame.dir.name,
                        sizeBytes = frame.totalBytes,
                        isDirectory = true,
                        fileCount = frame.fileCount,
                        dirCount = frame.dirCount,
                        lastModifiedMillis = frame.dir.lastModified()
                    )
                    offerTopK(largestFoldersHeap, dirItem, TOP_ITEMS_LIMIT)
                    if (frame.depth == 1) {
                        immediateChildren.add(dirItem)
                    }
                }
            }
        }

        StrataFolderAnalysis(
            currentPath = rootPath,
            totalBytes = rootSummaryBytes,
            fileCount = rootSummaryFiles,
            dirCount = rootSummaryDirs,
            archivesBytes = archivesBytes,
            mediaBytes = mediaBytes,
            apksBytes = apksBytes,
            documentsBytes = documentsBytes,
            codeBytes = codeBytes,
            otherBytes = otherBytes,
            immediateChildren = immediateChildren.sortedByDescending { it.sizeBytes },
            largestFiles = largestFilesHeap.sortedByDescending { it.sizeBytes },
            largestFolders = largestFoldersHeap.sortedByDescending { it.sizeBytes }
        )
    }

    suspend fun scanReclaimables(
        rootPath: String,
        staleDaysThreshold: Int = 90,
        userProtectedPaths: Set<String> = emptySet(),
        excludedScanPaths: Set<String> = emptySet(),
        primaryRoot: String = rootPath,
        includeProtectedFolders: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): StrataReclaimResult = withContext(Dispatchers.IO) {
        val items = ArrayList<StrataReclaimItem>()
        val clampedDays = staleDaysThreshold.coerceAtLeast(1)
        val staleCutoffMillis = nowMillis - clampedDays * MILLIS_PER_DAY

        val rootDir = File(rootPath)
        val rootIsProtected = !includeProtectedFolders && PathProtectionPolicy.isProtected(
            path = rootDir.absolutePath,
            userProtectedPaths = userProtectedPaths,
            primaryRoot = primaryRoot
        )
        if (rootDir.exists() && rootDir.isDirectory && rootDir.canRead() && !isSymlink(rootDir) &&
            !PathProtectionPolicy.isExcluded(rootDir.absolutePath, excludedScanPaths) &&
            !rootIsProtected
        ) {
            val visitedCanon = HashSet<String>()
            visitedCanon.add(canonicalOrAbsolute(rootDir))

            val stack = ArrayDeque<ReclaimDirFrame>()
            val rootChildren = rootDir.listFiles()?.toList()
            stack.addLast(
                ReclaimDirFrame(
                    dir = rootDir,
                    depth = 0,
                    children = rootChildren,
                    recursivelyEmpty = rootChildren != null
                )
            )

            while (stack.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val frame = stack.last()
                val children = frame.children

                if (children != null && frame.index < children.size) {
                    val child = children[frame.index++]
                    val childPath = child.absolutePath

                    if (isSymlink(child)) {
                        frame.recursivelyEmpty = false
                        continue
                    }

                    if (PathProtectionPolicy.isExcluded(childPath, excludedScanPaths)) {
                        frame.recursivelyEmpty = false
                        continue
                    }

                    if (!includeProtectedFolders && PathProtectionPolicy.isProtected(
                            path = childPath,
                            userProtectedPaths = userProtectedPaths,
                            primaryRoot = primaryRoot
                        )
                    ) {
                        frame.recursivelyEmpty = false
                        continue
                    }

                    if (child.isDirectory) {
                        val canon = canonicalOrAbsolute(child)
                        if (visitedCanon.add(canon)) {
                            val subChildren = child.listFiles()?.toList()
                            stack.addLast(
                                ReclaimDirFrame(
                                    dir = child,
                                    depth = frame.depth + 1,
                                    children = subChildren,
                                    recursivelyEmpty = subChildren != null
                                )
                            )
                        } else {
                            frame.recursivelyEmpty = false
                        }
                    } else {
                        frame.recursivelyEmpty = false
                        classifyReclaimableFile(
                            file = child,
                            staleCutoffMillis = staleCutoffMillis,
                            staleDaysThreshold = clampedDays,
                            nowMillis = nowMillis,
                            userProtectedPaths = userProtectedPaths,
                            primaryRoot = primaryRoot
                        )?.let { items.add(it) }
                    }
                } else {
                    stack.removeLast()
                    for (subRes in frame.childDirResults) {
                        val isSubProtected = PathProtectionPolicy.isProtected(
                            path = subRes.dir.absolutePath,
                            userProtectedPaths = userProtectedPaths,
                            primaryRoot = primaryRoot
                        )
                        if (!subRes.recursivelyEmpty || isSubProtected) {
                            frame.recursivelyEmpty = false
                        }
                    }

                    // Emit topmost recursively-empty folders when current frame is NOT recursively empty,
                    // OR at root (depth == 0) since root itself is never reported as an empty folder.
                    if (!frame.recursivelyEmpty || frame.depth == 0) {
                        for (subRes in frame.childDirResults) {
                            if (!subRes.recursivelyEmpty) continue
                            val subPath = subRes.dir.absolutePath
                            val isProt = PathProtectionPolicy.isProtected(
                                path = subPath,
                                userProtectedPaths = userProtectedPaths,
                                primaryRoot = primaryRoot
                            )
                            val isExcl = PathProtectionPolicy.isExcluded(subPath, excludedScanPaths)
                            if (!isProt && !isExcl) {
                                items.add(
                                    StrataReclaimItem(
                                        path = subPath,
                                        name = subRes.dir.name,
                                        sizeBytes = 0L,
                                        isDirectory = true,
                                        lastModifiedMillis = subRes.dir.lastModified(),
                                        category = StrataReclaimCategory.EMPTY_FOLDERS,
                                        reason = "Empty directory",
                                        isProtected = false,
                                        isAutoSelected = true
                                    )
                                )
                            }
                        }
                    }

                    if (stack.isNotEmpty()) {
                        stack.last().childDirResults.add(
                            EmptyDirResult(
                                dir = frame.dir,
                                recursivelyEmpty = frame.recursivelyEmpty
                            )
                        )
                    }
                }
            }
        }

        // Uninstalled app leftovers (Android/data and Android/obb)
        val pkgProvider = installedPackageProvider
        if (pkgProvider != null) {
            val installedPackages = pkgProvider.getInstalledPackages()
            if (installedPackages.isNotEmpty()) {
                val parentDirs = buildSet {
                    if (primaryRoot.isNotBlank()) {
                        add(PathProtectionPolicy.normalizePath("$primaryRoot/Android/data"))
                        add(PathProtectionPolicy.normalizePath("$primaryRoot/Android/obb"))
                    }
                    if (rootPath.isNotBlank()) {
                        add(PathProtectionPolicy.normalizePath("$rootPath/Android/data"))
                        add(PathProtectionPolicy.normalizePath("$rootPath/Android/obb"))
                    }
                }
                val seenLeftoverPaths = HashSet<String>()
                for (parentDir in parentDirs) {
                    currentCoroutineContext().ensureActive()
                    if (PathProtectionPolicy.isExcluded(parentDir, excludedScanPaths)) continue
                    val candidates = runCatching { pkgProvider.listPackageDirs(parentDir) }
                        .getOrDefault(emptyList())
                    for (cand in candidates) {
                        val pkg = cand.packageName
                        if (pkg == ".nomedia" || pkg == SELF_PACKAGE_NAME) continue
                        if (!PACKAGE_ID_REGEX.matches(pkg)) continue
                        if (pkg in installedPackages) continue

                        val normCandPath = PathProtectionPolicy.normalizePath(cand.path)
                        if (!seenLeftoverPaths.add(normCandPath)) continue
                        if (PathProtectionPolicy.isExcluded(normCandPath, excludedScanPaths)) continue

                        val isProt = PathProtectionPolicy.isProtected(
                            path = normCandPath,
                            userProtectedPaths = userProtectedPaths,
                            primaryRoot = primaryRoot
                        )
                        if (!includeProtectedFolders && isProt) continue
                        items.add(
                            StrataReclaimItem(
                                path = cand.path,
                                name = pkg,
                                sizeBytes = cand.sizeBytes.coerceAtLeast(0L),
                                isDirectory = true,
                                lastModifiedMillis = cand.lastModifiedMillis,
                                category = StrataReclaimCategory.APP_LEFTOVERS,
                                reason = "Uninstalled app folder",
                                isProtected = isProt,
                                isAutoSelected = false,
                                requiresDirectRemoval = cand.requiresDirectRemoval
                            )
                        )
                    }
                }
            }
        }

        val appCacheBytes = appCacheProvider?.let {
            runCatching { it.measureCacheBytes() }.getOrDefault(0L)
        } ?: 0L

        StrataReclaimResult(
            rootPath = rootPath,
            items = items.sortedWith(
                compareBy<StrataReclaimItem> { !it.isAutoSelected }
                    .thenByDescending { it.sizeBytes }
                    .thenBy { it.name.lowercase() }
            ),
            appCacheBytes = appCacheBytes.coerceAtLeast(0L),
            staleDaysThreshold = clampedDays
        )
    }

    suspend fun findDuplicates(
        rootPath: String,
        minSizeBytes: Long = 1024L,
        userProtectedPaths: Set<String> = emptySet(),
        excludedScanPaths: Set<String> = emptySet(),
        primaryRoot: String = rootPath
    ): List<StrataDuplicateGroup> = withContext(Dispatchers.IO) {
        val rootDir = File(rootPath)
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead() || isSymlink(rootDir)) {
            return@withContext emptyList()
        }
        if (PathProtectionPolicy.isExcluded(rootDir.absolutePath, excludedScanPaths)) {
            return@withContext emptyList()
        }

        // Stage 1: Group candidate files >= minSizeBytes by exact file size
        val bySize = HashMap<Long, MutableList<File>>()
        val visitedCanon = HashSet<String>()
        visitedCanon.add(canonicalOrAbsolute(rootDir))

        val stack = ArrayDeque<File>()
        stack.addLast(rootDir)
        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                currentCoroutineContext().ensureActive()
                if (isSymlink(child)) continue
                val childPath = child.absolutePath
                if (PathProtectionPolicy.isExcluded(childPath, excludedScanPaths)) continue

                if (child.isDirectory) {
                    val canon = canonicalOrAbsolute(child)
                    if (visitedCanon.add(canon)) {
                        stack.addLast(child)
                    }
                } else if (child.isFile) {
                    val size = child.length()
                    if (size >= minSizeBytes) {
                        bySize.getOrPut(size) { ArrayList(2) }.add(child)
                    }
                }
            }
        }

        // Stage 2: 16 KB head + 16 KB tail partial SHA-256 fingerprint
        val byPartial = HashMap<Pair<Long, String>, MutableList<File>>()
        for ((size, files) in bySize) {
            if (files.size < 2) continue
            for (file in files) {
                currentCoroutineContext().ensureActive()
                val partial = computePartialFingerprint(file, size) ?: continue
                byPartial.getOrPut(size to partial) { ArrayList(2) }.add(file)
            }
        }

        // Stage 3: Full streaming SHA-256
        val groups = ArrayList<StrataDuplicateGroup>()
        for ((sizeAndPartial, candidates) in byPartial) {
            if (candidates.size < 2) continue
            val size = sizeAndPartial.first
            val byFullHash = HashMap<String, MutableList<File>>()
            for (file in candidates) {
                currentCoroutineContext().ensureActive()
                val fullHash = computeFullSha256(file) ?: continue
                byFullHash.getOrPut(fullHash) { ArrayList(2) }.add(file)
            }
            for ((sha256, dupFiles) in byFullHash) {
                if (dupFiles.size < 2) continue
                val entries = dupFiles.map { f ->
                    val path = f.absolutePath
                    StrataDuplicateEntry(
                        path = path,
                        name = f.name,
                        parentPath = f.parent ?: "",
                        lastModifiedMillis = f.lastModified(),
                        isProtected = PathProtectionPolicy.isProtected(
                            path = path,
                            userProtectedPaths = userProtectedPaths,
                            primaryRoot = primaryRoot
                        )
                    )
                }.sortedBy { it.path }

                groups.add(
                    StrataDuplicateGroup(
                        sha256 = sha256,
                        fileSize = size,
                        entries = entries
                    )
                )
            }
        }

        groups.sortedWith(
            compareByDescending<StrataDuplicateGroup> { it.reclaimableBytes }
                .thenByDescending { it.fileSize }
        )
    }

    private fun classifyReclaimableFile(
        file: File,
        staleCutoffMillis: Long,
        staleDaysThreshold: Int,
        nowMillis: Long,
        userProtectedPaths: Set<String>,
        primaryRoot: String
    ): StrataReclaimItem? {
        val name = file.name
        val lower = name.lowercase()
        val ext = file.extension.lowercase()
        val path = file.absolutePath
        val size = file.length().coerceAtLeast(0L)
        val mod = file.lastModified()

        val isPathProtected = PathProtectionPolicy.isProtected(
            path = path,
            userProtectedPaths = userProtectedPaths,
            primaryRoot = primaryRoot
        )
        val isPersonal = PathProtectionPolicy.isPersonalMediaOrDocument(name)

        // 1. Temp & Log junk
        if (lower in TEMP_NAMES || ext in TEMP_EXTENSIONS || lower.endsWith("~")) {
            return StrataReclaimItem(
                path = path,
                name = name,
                sizeBytes = size,
                isDirectory = false,
                lastModifiedMillis = mod,
                category = StrataReclaimCategory.TEMP_JUNK,
                reason = "Temporary or log file",
                isProtected = isPathProtected,
                isAutoSelected = !isPathProtected
            )
        }

        // 2. Installer APKs
        if (ext in APK_EXTENSIONS) {
            val info = runCatching { apkClassifier.classify(file, nowMillis) }.getOrNull()
            return StrataReclaimItem(
                path = path,
                name = name,
                sizeBytes = size,
                isDirectory = false,
                lastModifiedMillis = mod,
                category = StrataReclaimCategory.STALE_APKS,
                reason = info?.reason ?: "Installer package",
                isProtected = isPathProtected,
                isAutoSelected = false
            )
        }

        // 3. Large files (>= 50 MB)
        if (size >= LARGE_FILE_THRESHOLD_BYTES) {
            val reason = if (isPersonal) "Large personal file (>= 50 MB)" else "Large file (>= 50 MB)"
            return StrataReclaimItem(
                path = path,
                name = name,
                sizeBytes = size,
                isDirectory = false,
                lastModifiedMillis = mod,
                category = StrataReclaimCategory.LARGE_FILES,
                reason = reason,
                isProtected = isPathProtected || isPersonal,
                isAutoSelected = false
            )
        }

        // 4. Stale files (>= 64 KB and untouched for >= staleDaysThreshold)
        if (size >= STALE_FILE_MIN_BYTES && mod in 1L..staleCutoffMillis) {
            val ageDays = ((nowMillis - mod) / MILLIS_PER_DAY).coerceAtLeast(staleDaysThreshold.toLong())
            val reason = if (isPersonal) {
                "Personal file untouched for $ageDays days"
            } else {
                "Untouched for $ageDays days"
            }
            return StrataReclaimItem(
                path = path,
                name = name,
                sizeBytes = size,
                isDirectory = false,
                lastModifiedMillis = mod,
                category = StrataReclaimCategory.STALE_FILES,
                reason = reason,
                isProtected = isPathProtected || isPersonal,
                isAutoSelected = false
            )
        }

        return null
    }

    private fun computePartialFingerprint(file: File, fileSize: Long): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            RandomAccessFile(file, "r").use { raf ->
                if (fileSize <= PARTIAL_WINDOW_BYTES * 2L) {
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = raf.read(buf)
                        if (n <= 0) break
                        digest.update(buf, 0, n)
                    }
                } else {
                    val head = ByteArray(PARTIAL_WINDOW_BYTES)
                    raf.readFully(head)
                    digest.update(head)

                    raf.seek(fileSize - PARTIAL_WINDOW_BYTES)
                    val tail = ByteArray(PARTIAL_WINDOW_BYTES)
                    raf.readFully(tail)
                    digest.update(tail)
                }
            }
            digest.digest().toHexString()
        }.getOrNull()
    }

    private suspend fun computeFullSha256(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(HASH_BUFFER_BYTES)
            file.inputStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            digest.digest().toHexString()
        }.getOrNull()
    }

    private fun ByteArray.toHexString(): String {
        val hexChars = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hexChars[i * 2] = HEX_DIGITS[v ushr 4]
            hexChars[i * 2 + 1] = HEX_DIGITS[v and 0x0F]
        }
        return String(hexChars)
    }

    private fun offerTopK(
        heap: PriorityQueue<StrataDrillItem>,
        item: StrataDrillItem,
        limit: Int
    ) {
        if (heap.size < limit) {
            heap.offer(item)
        } else {
            val smallest = heap.peek()
            if (smallest != null && item.sizeBytes > smallest.sizeBytes) {
                heap.poll()
                heap.offer(item)
            }
        }
    }

    private fun emptyAnalysis(rootPath: String) = StrataFolderAnalysis(
        currentPath = rootPath,
        totalBytes = 0L,
        fileCount = 0L,
        dirCount = 0L,
        archivesBytes = 0L,
        mediaBytes = 0L,
        apksBytes = 0L,
        documentsBytes = 0L,
        codeBytes = 0L,
        otherBytes = 0L,
        immediateChildren = emptyList(),
        largestFiles = emptyList(),
        largestFolders = emptyList()
    )

    private fun isSymlink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private fun canonicalOrAbsolute(file: File): String =
        runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)

    private enum class FileCategoryBucket {
        APK, ARCHIVE, MEDIA, DOCUMENT, CODE, OTHER
    }

    private fun classifyCategory(name: String): FileCategoryBucket {
        val lower = name.lowercase()
        val ext = lower.substringAfterLast('.', "")
        if (ext in APK_EXTENSIONS) return FileCategoryBucket.APK
        if (StorageNode.ARCHIVE_MULTI_EXTENSIONS.any { lower.endsWith(it) } || ext in StorageNode.ARCHIVE_EXTENSIONS) {
            return FileCategoryBucket.ARCHIVE
        }
        if (ext in MEDIA_EXTENSIONS) return FileCategoryBucket.MEDIA
        if (ext in DOCUMENT_EXTENSIONS) return FileCategoryBucket.DOCUMENT
        if (ext in CODE_EXTENSIONS) return FileCategoryBucket.CODE
        return FileCategoryBucket.OTHER
    }

    companion object {
        private const val TOP_ITEMS_LIMIT = 50
        private const val MILLIS_PER_DAY = 24L * 3600L * 1000L
        private const val LARGE_FILE_THRESHOLD_BYTES = 50L * 1024L * 1024L
        private const val STALE_FILE_MIN_BYTES = 64L * 1024L
        private const val PARTIAL_WINDOW_BYTES = 16 * 1024
        private const val HASH_BUFFER_BYTES = 128 * 1024
        private const val SELF_PACKAGE_NAME = "com.arca.expressive"

        private val HEX_DIGITS = "0123456789abcdef".toCharArray()
        private val PACKAGE_ID_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

        private val TEMP_EXTENSIONS = setOf(
            "tmp", "temp", "log", "bak", "old", "chk", "dmp", "part", "crdownload"
        )
        private val TEMP_NAMES = setOf("thumbs.db", ".ds_store", "desktop.ini")
        private val APK_EXTENSIONS = setOf("apk", "apks", "xapk", "apkm")

        private val MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif",
            "svg", "ico", "tiff", "tif", "raw", "dng", "cr2", "nef", "arw",
            "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "flv", "wmv", "ts", "m2ts", "mpeg", "mpg",
            "mp3", "flac", "wav", "ogg", "opus", "m4a", "aac", "wma", "alac", "aiff", "mid", "midi"
        )
        private val DOCUMENT_EXTENSIONS = setOf(
            "pdf", "epub", "djvu", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "odt", "ods", "odp", "rtf", "cbz", "cbr"
        )
        private val CODE_EXTENSIONS = setOf(
            "txt", "md", "json", "jsonl", "ndjson", "xml", "yaml", "yml", "toml",
            "ini", "conf", "cfg", "properties", "env", "gitignore", "gitattributes", "editorconfig",
            "kt", "kts", "java", "rs", "py", "pyw", "js", "jsx", "ts", "tsx", "c", "cpp",
            "cc", "h", "hpp", "go", "dart", "swift", "rb", "php", "lua", "zig", "scala",
            "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "gradle", "cmake", "makefile",
            "sql", "html", "htm", "css", "scss", "csv", "tsv", "diff", "patch",
            "proto", "graphql", "tex", "rst", "adoc", "plist", "lock"
        )
    }
}
