package com.arca.expressive.search

import com.arca.expressive.storage.BackendKind
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.model.SearchFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class SearchArchiveEntry(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val compressedSize: Long,
    val crc32: Long,
    val modifiedSeconds: Long,
    val isEncrypted: Boolean,
    val method: String
)

interface ArchiveEntryProvider {
    fun listEntries(archiveFile: File): List<SearchArchiveEntry>
}

class ZipArchiveEntryProvider : ArchiveEntryProvider {

    override fun listEntries(archiveFile: File): List<SearchArchiveEntry> {
        val ext = archiveFile.extension.lowercase()
        if (ext !in ZIP_COMPATIBLE_EXTENSIONS) {
            return emptyList()
        }
        return runCatching {
            ZipFile(archiveFile).use { zip ->
                val result = ArrayList<SearchArchiveEntry>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val cleanPath = entry.name.replace('\\', '/').trim('/')
                    if (cleanPath.isEmpty()) continue
                    val name = cleanPath.substringAfterLast('/')
                    if (name.isEmpty()) continue
                    val modSec = if (entry.time >= 0L) entry.time / 1000L else 0L
                    val method = when (entry.method) {
                        ZipEntry.DEFLATED -> "DEFLATE"
                        ZipEntry.STORED -> "STORE"
                        else -> "ZIP"
                    }
                    result.add(
                        SearchArchiveEntry(
                            path = cleanPath,
                            name = name,
                            isDir = entry.isDirectory,
                            size = entry.size.coerceAtLeast(0L),
                            compressedSize = entry.compressedSize.coerceAtLeast(0L),
                            crc32 = entry.crc.coerceAtLeast(0L),
                            modifiedSeconds = modSec,
                            isEncrypted = false,
                            method = method
                        )
                    )
                }
                result
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val ZIP_COMPATIBLE_EXTENSIONS = setOf(
            "zip", "apk", "apks", "xapk", "apkm", "jar", "cbz"
        )
    }
}

data class DeepSearchQuery(
    val rootPath: String,
    val query: String,
    val fileType: SearchFileType = SearchFileType.ALL,
    val recursive: Boolean = true,
    val includeHidden: Boolean = true,
    val searchInArchives: Boolean = true
)

data class DeepSearchHit(
    val node: StorageNode,
    val score: Int
)

data class DeepSearchBatch(
    val hits: List<DeepSearchHit>,
    val scannedFiles: Int,
    val scannedDirs: Int,
    val isComplete: Boolean
)

class DeepSearchEngine(
    private val archiveEntryProvider: ArchiveEntryProvider = ZipArchiveEntryProvider(),
    private val workerConcurrency: Int = 4,
    archiveCacheMaxEntries: Int = 128
) {

    private data class ArchiveCacheKey(
        val absolutePath: String,
        val lastModifiedMillis: Long,
        val lengthBytes: Long
    )

    private val archiveCacheLock = Any()
    private val archiveCache = object : LinkedHashMap<ArchiveCacheKey, List<SearchArchiveEntry>>(
        archiveCacheMaxEntries.coerceAtLeast(16),
        0.75f,
        true
    ) {
        private val maxEntries = archiveCacheMaxEntries.coerceAtLeast(1)
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<ArchiveCacheKey, List<SearchArchiveEntry>>?
        ): Boolean = size > maxEntries
    }

    fun search(request: DeepSearchQuery): Flow<DeepSearchBatch> = channelFlow {
        val rootDir = File(request.rootPath)
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) {
            send(
                DeepSearchBatch(
                    hits = emptyList(),
                    scannedFiles = 0,
                    scannedDirs = 0,
                    isComplete = true
                )
            )
            return@channelFlow
        }

        val rootIsSymlink = runCatching { Files.isSymbolicLink(rootDir.toPath()) }.getOrDefault(false)
        if (rootIsSymlink) {
            send(
                DeepSearchBatch(
                    hits = emptyList(),
                    scannedFiles = 0,
                    scannedDirs = 0,
                    isComplete = true
                )
            )
            return@channelFlow
        }

        val visitedCanonicalDirs = ConcurrentHashMap.newKeySet<String>()
        val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        visitedCanonicalDirs.add(rootCanon)

        val dirChannel = Channel<File>(Channel.UNLIMITED)
        val pendingDirs = AtomicInteger(1)
        dirChannel.trySend(rootDir)

        val hitChannel = Channel<DeepSearchHit>(Channel.UNLIMITED)
        val scannedFiles = AtomicInteger(0)
        val scannedDirs = AtomicInteger(0)
        val normalizedQuery = request.query.trim()
        val hasQuery = normalizedQuery.isNotEmpty()

        val workersJob = launch {
            coroutineScope {
                val workersCount = workerConcurrency.coerceIn(1, 8)
                repeat(workersCount) {
                    launch {
                        for (dir in dirChannel) {
                            try {
                                currentCoroutineContext().ensureActive()
                                processDirectory(
                                    dir = dir,
                                    request = request,
                                    normalizedQuery = normalizedQuery,
                                    visitedCanonicalDirs = visitedCanonicalDirs,
                                    dirChannel = dirChannel,
                                    pendingDirs = pendingDirs,
                                    hitChannel = hitChannel,
                                    scannedFiles = scannedFiles,
                                    scannedDirs = scannedDirs
                                )
                            } finally {
                                if (pendingDirs.decrementAndGet() == 0) {
                                    dirChannel.close()
                                }
                            }
                        }
                    }
                }
            }
        }

        val closerJob = launch {
            workersJob.join()
            hitChannel.close()
        }

        val allHits = ArrayList<DeepSearchHit>(128)
        var newSinceEmit = 0
        var lastEmitTime = System.currentTimeMillis()

        while (true) {
            currentCoroutineContext().ensureActive()
            val now = System.currentTimeMillis()
            val remainingMs = (BATCH_INTERVAL_MS - (now - lastEmitTime)).coerceAtLeast(1L)
            val result = withTimeoutOrNull(remainingMs) { hitChannel.receiveCatching() }

            if (result == null) {
                if (newSinceEmit > 0) {
                    send(
                        DeepSearchBatch(
                            hits = snapshotHits(allHits, hasQuery),
                            scannedFiles = scannedFiles.get(),
                            scannedDirs = scannedDirs.get(),
                            isComplete = false
                        )
                    )
                    newSinceEmit = 0
                }
                lastEmitTime = System.currentTimeMillis()
                continue
            }

            if (result.isClosed) {
                while (true) {
                    val extra = hitChannel.tryReceive().getOrNull() ?: break
                    allHits.add(extra)
                }
                break
            }

            result.getOrNull()?.let { firstHit ->
                allHits.add(firstHit)
                newSinceEmit++
                while (newSinceEmit < BATCH_HIT_THRESHOLD) {
                    val extra = hitChannel.tryReceive().getOrNull() ?: break
                    allHits.add(extra)
                    newSinceEmit++
                }
            }

            val currentNow = System.currentTimeMillis()
            if (newSinceEmit >= BATCH_HIT_THRESHOLD ||
                (newSinceEmit > 0 && currentNow - lastEmitTime >= BATCH_INTERVAL_MS)
            ) {
                send(
                    DeepSearchBatch(
                        hits = snapshotHits(allHits, hasQuery),
                        scannedFiles = scannedFiles.get(),
                        scannedDirs = scannedDirs.get(),
                        isComplete = false
                    )
                )
                newSinceEmit = 0
                lastEmitTime = currentNow
            }
        }

        closerJob.join()

        send(
            DeepSearchBatch(
                hits = snapshotHits(allHits, hasQuery),
                scannedFiles = scannedFiles.get(),
                scannedDirs = scannedDirs.get(),
                isComplete = true
            )
        )
    }.flowOn(Dispatchers.IO)

    private suspend fun processDirectory(
        dir: File,
        request: DeepSearchQuery,
        normalizedQuery: String,
        visitedCanonicalDirs: MutableSet<String>,
        dirChannel: Channel<File>,
        pendingDirs: AtomicInteger,
        hitChannel: Channel<DeepSearchHit>,
        scannedFiles: AtomicInteger,
        scannedDirs: AtomicInteger
    ) {
        scannedDirs.incrementAndGet()
        val children = dir.listFiles() ?: return

        for (child in children) {
            currentCoroutineContext().ensureActive()
            val name = child.name
            val hidden = name.startsWith(".")
            if (!request.includeHidden && hidden) continue

            val isSymlink = runCatching { Files.isSymbolicLink(child.toPath()) }.getOrDefault(false)
            if (isSymlink) continue

            val isDir = child.isDirectory
            val path = child.absolutePath

            if (isDir) {
                // Filter-before-stat: evaluate type & query before calling lastModified()
                if (matchesFileTypeWithoutStat(name, isDirectory = true, fileType = request.fileType)) {
                    val match = FuzzyMatcher.scoreMatch(normalizedQuery, name, path)
                    if (match.matched) {
                        val node = StorageNode(
                            id = path,
                            name = name,
                            path = path,
                            isDirectory = true,
                            size = 0L,
                            lastModifiedMillis = child.lastModified(),
                            isSymlink = false,
                            isHidden = hidden,
                            backend = BackendKind.POSIX
                        )
                        hitChannel.trySend(DeepSearchHit(node, match.score))
                    }
                }

                if (request.recursive) {
                    val canon = runCatching { child.canonicalPath }.getOrDefault(path)
                    if (visitedCanonicalDirs.add(canon)) {
                        pendingDirs.incrementAndGet()
                        if (!dirChannel.trySend(child).isSuccess) {
                            pendingDirs.decrementAndGet()
                        }
                    }
                }
            } else {
                scannedFiles.incrementAndGet()

                // Filter-before-stat: run extension + fuzzy match before calling length()/lastModified()
                if (matchesFileTypeWithoutStat(name, isDirectory = false, fileType = request.fileType)) {
                    val match = FuzzyMatcher.scoreMatch(normalizedQuery, name, path)
                    if (match.matched) {
                        val node = StorageNode(
                            id = path,
                            name = name,
                            path = path,
                            isDirectory = false,
                            size = child.length(),
                            lastModifiedMillis = child.lastModified(),
                            isSymlink = false,
                            isHidden = hidden,
                            backend = BackendKind.POSIX
                        )
                        hitChannel.trySend(DeepSearchHit(node, match.score))
                    }
                }

                // Archive entry search
                if (request.searchInArchives && isSupportedArchiveName(name)) {
                    searchInsideArchive(
                        archiveFile = child,
                        request = request,
                        normalizedQuery = normalizedQuery,
                        hitChannel = hitChannel
                    )
                }
            }
        }
    }

    private suspend fun searchInsideArchive(
        archiveFile: File,
        request: DeepSearchQuery,
        normalizedQuery: String,
        hitChannel: Channel<DeepSearchHit>
    ) {
        val entries = getArchiveEntriesCached(archiveFile)
        if (entries.isEmpty()) return

        val archiveAbsPath = archiveFile.absolutePath
        val archiveName = archiveFile.name
        val seenPaths = HashSet<String>(entries.size)

        for (entry in entries) {
            currentCoroutineContext().ensureActive()
            val cleanInternalPath = entry.path.replace('\\', '/').trim('/')
            if (cleanInternalPath.isEmpty()) continue
            if (!seenPaths.add(cleanInternalPath)) continue

            val entryHidden = entry.name.startsWith(".") || isAnySegmentHidden(cleanInternalPath)
            if (!request.includeHidden && entryHidden) continue

            if (!matchesFileTypeWithoutStat(entry.name, entry.isDir, request.fileType)) continue

            val candidatePath = "$archiveName/$cleanInternalPath"
            val match = FuzzyMatcher.scoreMatch(normalizedQuery, entry.name, candidatePath)
            if (!match.matched) continue

            val node = StorageNode(
                id = "arc:$archiveAbsPath::$cleanInternalPath",
                name = entry.name,
                path = "$archiveAbsPath/$cleanInternalPath",
                isDirectory = entry.isDir,
                size = if (entry.isDir) 0L else entry.size,
                compressedSize = entry.compressedSize,
                lastModifiedMillis = entry.modifiedSeconds * 1000L,
                isHidden = entryHidden,
                backend = BackendKind.ARCHIVE_VIRTUAL,
                archiveContainerPath = archiveAbsPath,
                archiveInternalPath = cleanInternalPath,
                isEncrypted = entry.isEncrypted,
                compressionMethod = entry.method,
                crc32 = entry.crc32
            )
            hitChannel.trySend(DeepSearchHit(node, match.score))
        }
    }

    private fun getArchiveEntriesCached(archiveFile: File): List<SearchArchiveEntry> {
        val key = ArchiveCacheKey(
            absolutePath = archiveFile.absolutePath,
            lastModifiedMillis = archiveFile.lastModified(),
            lengthBytes = archiveFile.length()
        )
        synchronized(archiveCacheLock) {
            archiveCache[key]?.let { return it }
        }
        val listed = runCatching { archiveEntryProvider.listEntries(archiveFile) }.getOrDefault(emptyList())
        synchronized(archiveCacheLock) {
            archiveCache[key] = listed
        }
        return listed
    }

    private fun snapshotHits(hits: List<DeepSearchHit>, sortByScore: Boolean): List<DeepSearchHit> {
        if (!sortByScore) return hits.toList()
        return hits.sortedWith(
            compareByDescending<DeepSearchHit> { it.score }
                .thenBy { it.node.isDirectory.not() }
                .thenBy { it.node.name.lowercase() }
        )
    }

    private fun isAnySegmentHidden(path: String): Boolean {
        var start = 0
        val len = path.length
        while (start < len) {
            if (path[start] == '.') return true
            val slash = path.indexOf('/', start)
            if (slash < 0) break
            start = slash + 1
        }
        return false
    }

    private fun isSupportedArchiveName(name: String): Boolean {
        val lower = name.lowercase()
        if (StorageNode.ARCHIVE_MULTI_EXTENSIONS.any { lower.endsWith(it) }) {
            return true
        }
        val ext = lower.substringAfterLast('.', "")
        return ext.isNotEmpty() && ext in StorageNode.ARCHIVE_EXTENSIONS
    }

    private fun matchesFileTypeWithoutStat(
        name: String,
        isDirectory: Boolean,
        fileType: SearchFileType
    ): Boolean {
        return when (fileType) {
            SearchFileType.ALL -> true
            SearchFileType.FOLDERS -> isDirectory
            SearchFileType.ARCHIVES -> !isDirectory && isSupportedArchiveName(name)
            SearchFileType.APKS -> !isDirectory && name.substringAfterLast('.', "").lowercase() in APK_EXTENSIONS
            SearchFileType.IMAGES -> !isDirectory && name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS
            SearchFileType.VIDEOS -> !isDirectory && name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS
            SearchFileType.AUDIO -> !isDirectory && name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS
            SearchFileType.DOCUMENTS -> !isDirectory && name.substringAfterLast('.', "").lowercase() in DOCUMENT_EXTENSIONS
            SearchFileType.CODE -> !isDirectory && name.substringAfterLast('.', "").lowercase() in CODE_EXTENSIONS
        }
    }

    companion object {
        private const val BATCH_INTERVAL_MS = 100L
        private const val BATCH_HIT_THRESHOLD = 40

        private val APK_EXTENSIONS = setOf("apk", "apks", "xapk", "apkm")
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif",
            "svg", "ico", "tiff", "tif", "raw", "dng", "cr2", "nef", "arw"
        )
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "flv", "wmv", "ts", "m2ts", "mpeg", "mpg"
        )
        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "ogg", "opus", "m4a", "aac", "wma", "alac", "aiff", "mid", "midi"
        )
        private val DOCUMENT_EXTENSIONS = setOf(
            "pdf", "epub", "djvu", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "odt", "ods", "odp", "rtf", "cbz", "cbr"
        )
        private val CODE_EXTENSIONS = setOf(
            "txt", "md", "json", "jsonl", "ndjson", "xml", "yaml", "yml", "toml", "log",
            "ini", "conf", "cfg", "properties", "env", "gitignore", "gitattributes", "editorconfig",
            "kt", "kts", "java", "rs", "py", "pyw", "js", "jsx", "ts", "tsx", "c", "cpp",
            "cc", "h", "hpp", "go", "dart", "swift", "rb", "php", "lua", "zig", "scala",
            "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "gradle", "cmake", "makefile",
            "sql", "html", "htm", "css", "scss", "csv", "tsv", "svg", "diff", "patch",
            "proto", "graphql", "tex", "rst", "adoc", "plist", "lock"
        )
    }
}
