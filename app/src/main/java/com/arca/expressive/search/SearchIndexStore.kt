package com.arca.expressive.search

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.arca.expressive.ui.model.SearchFileType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import javax.inject.Inject
import javax.inject.Singleton

data class SearchIndexStats(
    val entryCount: Int = 0,
    val dirCount: Int = 0,
    val isIndexing: Boolean = false,
    val lastIndexedMillis: Long = 0L
)

data class SearchIndexedEntry(
    val path: String,
    val name: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModifiedMillis: Long,
    val extension: String
)

@Singleton
class SearchIndexStore @Inject constructor(
    @param:ApplicationContext context: Context
) {
    private val dbHelper = IndexDbHelper(context)
    private val writeMutex = Mutex()

    private val _stats = MutableStateFlow(SearchIndexStats())
    val stats: StateFlow<SearchIndexStats> = _stats.asStateFlow()

    init {
        // Load lightweight cached stats lazily on first refresh/query
    }

    suspend fun loadStats() = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val entries = countTable(db, TABLE_ENTRIES)
        val dirs = countTable(db, TABLE_DIRS)
        val last = readMetaLong(db, META_LAST_INDEXED)
        _stats.value = _stats.value.copy(
            entryCount = entries,
            dirCount = dirs,
            lastIndexedMillis = last
        )
    }

    fun hasEntries(): Boolean {
        return runCatching {
            val db = dbHelper.readableDatabase
            db.rawQuery("SELECT 1 FROM $TABLE_ENTRIES LIMIT 1", null).use { it.moveToFirst() }
        }.getOrDefault(false)
    }

    /**
     * Incrementally indexes [rootPath] into local SQLite.
     * Directories whose `lastModified` timestamp matches the recorded value are skipped
     * unless [forceFull] is true.
     */
    suspend fun refreshIndex(rootPath: String, forceFull: Boolean = false) = withContext(Dispatchers.IO) {
        val rootDir = File(rootPath)
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) return@withContext

        writeMutex.withLock {
            _stats.value = _stats.value.copy(isIndexing = true)
            try {
                val db = dbHelper.writableDatabase
                val knownDirTimes = if (forceFull) {
                    db.execSQL("DELETE FROM $TABLE_ENTRIES")
                    db.execSQL("DELETE FROM $TABLE_DIRS")
                    HashMap()
                } else {
                    loadDirTimestamps(db)
                }

                val seenDirs = HashSet<String>()
                val visitedCanon = HashSet<String>()
                val stack = ArrayDeque<File>()
                stack.addLast(rootDir)
                visitedCanon.add(canonicalOrAbsolute(rootDir))

                val pendingUpserts = ArrayList<ContentValues>(BATCH_SIZE)
                val pendingDirStates = ArrayList<Pair<String, Long>>(BATCH_SIZE)
                val changedDirs = ArrayList<String>()

                while (stack.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    val dir = stack.removeLast()
                    val dirPath = dir.absolutePath
                    if (isTrashPath(dir.name)) continue

                    seenDirs.add(dirPath)
                    val dirMod = dir.lastModified()
                    val prevMod = knownDirTimes[dirPath]
                    val children = dir.listFiles() ?: continue

                    val dirChanged = forceFull || prevMod == null || prevMod != dirMod
                    if (dirChanged) {
                        changedDirs.add(dirPath)
                        pendingDirStates.add(dirPath to dirMod)
                    }

                    for (child in children) {
                        if (isSymlink(child)) continue
                        if (isTrashPath(child.name)) continue
                        val isDir = child.isDirectory
                        if (dirChanged) {
                            val name = child.name
                            val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase()
                            val cv = ContentValues(8).apply {
                                put(COL_PATH, child.absolutePath)
                                put(COL_NAME, name)
                                put(COL_NAME_LOWER, name.lowercase())
                                put(COL_PARENT, dirPath)
                                put(COL_IS_DIR, if (isDir) 1 else 0)
                                put(COL_SIZE, if (isDir) 0L else child.length())
                                put(COL_LAST_MOD, child.lastModified())
                                put(COL_EXT, ext)
                            }
                            pendingUpserts.add(cv)
                            if (pendingUpserts.size >= BATCH_SIZE) {
                                flushUpserts(db, pendingUpserts, pendingDirStates)
                            }
                        }
                        if (isDir) {
                            val canon = canonicalOrAbsolute(child)
                            if (visitedCanon.add(canon)) {
                                stack.addLast(child)
                            }
                        }
                    }

                    if (dirChanged) {
                        // Purge entries belonging to this changed directory that are no longer on disk
                        val liveChildPaths = children
                            .asSequence()
                            .filter { !isSymlink(it) && !isTrashPath(it.name) }
                            .map { it.absolutePath }
                            .toSet()
                        if (prevMod != null) {
                            purgeDeletedChildren(db, dirPath, liveChildPaths)
                        }
                    }
                }

                if (pendingUpserts.isNotEmpty() || pendingDirStates.isNotEmpty()) {
                    flushUpserts(db, pendingUpserts, pendingDirStates)
                }

                // Prune directories that were removed since last scan
                if (!forceFull && knownDirTimes.isNotEmpty()) {
                    val rootPrefix = if (rootPath.endsWith("/")) rootPath else "$rootPath/"
                    val removedDirs = knownDirTimes.keys.filter {
                        (it == rootPath || it.startsWith(rootPrefix)) && it !in seenDirs
                    }
                    if (removedDirs.isNotEmpty()) {
                        db.beginTransaction()
                        try {
                            for (rm in removedDirs) {
                                db.delete(TABLE_DIRS, "$COL_PATH = ?", arrayOf(rm))
                                db.delete(TABLE_ENTRIES, "$COL_PARENT = ?", arrayOf(rm))
                            }
                            db.setTransactionSuccessful()
                        } finally {
                            db.endTransaction()
                        }
                    }
                }

                val now = System.currentTimeMillis()
                writeMetaLong(db, META_LAST_INDEXED, now)
                val entryCount = countTable(db, TABLE_ENTRIES)
                val dirCount = countTable(db, TABLE_DIRS)
                _stats.value = SearchIndexStats(
                    entryCount = entryCount,
                    dirCount = dirCount,
                    isIndexing = false,
                    lastIndexedMillis = now
                )
            } catch (t: Throwable) {
                _stats.value = _stats.value.copy(isIndexing = false)
                throw t
            }
        }
    }

    /**
     * Queries indexed entries for fast fuzzy matching.
     * Uses SQLite LIKE narrowing when the query is simple, plus a fuzzy-safe fallback.
     */
    suspend fun queryCandidates(
        rootPath: String,
        query: String,
        fileType: SearchFileType,
        includeHidden: Boolean,
        maxResults: Int = 800
    ): List<SearchIndexedEntry> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val normalizedRoot = rootPath.trimEnd('/')
        val rootPrefix = if (normalizedRoot.isEmpty()) "/" else "$normalizedRoot/"
        val trimmed = query.trim().lowercase()

        val whereParts = ArrayList<String>()
        val args = ArrayList<String>()

        whereParts.add("$COL_PATH LIKE ?")
        args.add("${escapeLike(rootPrefix)}%")

        if (!includeHidden) {
            whereParts.add("$COL_NAME NOT LIKE '.%'")
        }

        val typeClause = buildFileTypeClause(fileType)
        if (typeClause != null) {
            whereParts.add(typeClause)
        }

        // For non-empty queries, try fast substring/prefix match first.
        // If sparse (possible typo), also pull a broader set so FuzzyMatcher can recover typos.
        val results = LinkedHashMap<String, SearchIndexedEntry>()
        if (trimmed.isNotEmpty()) {
            val fastWhere = (whereParts + "$COL_NAME_LOWER LIKE ?").joinToString(" AND ")
            val fastArgs = (args + "%${escapeLike(trimmed)}%").toTypedArray()
            readEntries(db, fastWhere, fastArgs, maxResults, results)

            if (results.size < 40 && trimmed.length >= 2) {
                val anchor = trimmed.take(2)
                val wideWhere = (whereParts + "$COL_NAME_LOWER LIKE ?").joinToString(" AND ")
                val wideArgs = (args + "%${escapeLike(anchor)}%").toTypedArray()
                readEntries(db, wideWhere, wideArgs, maxResults, results)
            }
            if (results.size < 20 && trimmed.length >= 3) {
                val tailAnchor = trimmed.takeLast(2)
                val tailWhere = (whereParts + "$COL_NAME_LOWER LIKE ?").joinToString(" AND ")
                val tailArgs = (args + "%${escapeLike(tailAnchor)}%").toTypedArray()
                readEntries(db, tailWhere, tailArgs, maxResults, results)
            }
        } else {
            val allWhere = whereParts.joinToString(" AND ")
            readEntries(db, allWhere, args.toTypedArray(), maxResults, results)
        }

        results.values.toList()
    }

    suspend fun removePath(path: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val db = dbHelper.writableDatabase
            val prefix = "${escapeLike(path.trimEnd('/'))}/%"
            db.delete(TABLE_ENTRIES, "$COL_PATH = ? OR $COL_PATH LIKE ? ESCAPE '\\'", arrayOf(path, prefix))
            db.delete(TABLE_DIRS, "$COL_PATH = ? OR $COL_PATH LIKE ? ESCAPE '\\'", arrayOf(path, prefix))
            _stats.value = _stats.value.copy(
                entryCount = countTable(db, TABLE_ENTRIES),
                dirCount = countTable(db, TABLE_DIRS)
            )
        }
    }

    suspend fun upsertSingleFile(file: File) = withContext(Dispatchers.IO) {
        if (!file.exists() || isSymlink(file) || isTrashPath(file.name)) return@withContext
        val parent = file.parent ?: return@withContext
        writeMutex.withLock {
            val db = dbHelper.writableDatabase
            val isDir = file.isDirectory
            val name = file.name
            val cv = ContentValues(8).apply {
                put(COL_PATH, file.absolutePath)
                put(COL_NAME, name)
                put(COL_NAME_LOWER, name.lowercase())
                put(COL_PARENT, parent)
                put(COL_IS_DIR, if (isDir) 1 else 0)
                put(COL_SIZE, if (isDir) 0L else file.length())
                put(COL_LAST_MOD, file.lastModified())
                put(COL_EXT, if (isDir) "" else name.substringAfterLast('.', "").lowercase())
            }
            db.insertWithOnConflict(TABLE_ENTRIES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            _stats.value = _stats.value.copy(
                entryCount = countTable(db, TABLE_ENTRIES)
            )
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val db = dbHelper.writableDatabase
            db.execSQL("DELETE FROM $TABLE_ENTRIES")
            db.execSQL("DELETE FROM $TABLE_DIRS")
            writeMetaLong(db, META_LAST_INDEXED, 0L)
            _stats.value = SearchIndexStats()
        }
    }

    private fun readEntries(
        db: SQLiteDatabase,
        where: String,
        args: Array<String>,
        limit: Int,
        out: MutableMap<String, SearchIndexedEntry>
    ) {
        if (out.size >= limit) return
        val remaining = limit - out.size
        val sql = "SELECT $COL_PATH, $COL_NAME, $COL_PARENT, $COL_IS_DIR, $COL_SIZE, $COL_LAST_MOD, $COL_EXT " +
            "FROM $TABLE_ENTRIES WHERE $where ESCAPE '\\' LIMIT $remaining"
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val p = c.getString(0)
                if (p in out) continue
                out[p] = SearchIndexedEntry(
                    path = p,
                    name = c.getString(1),
                    parentPath = c.getString(2),
                    isDirectory = c.getInt(3) == 1,
                    size = c.getLong(4),
                    lastModifiedMillis = c.getLong(5),
                    extension = c.getString(6)
                )
            }
        }
    }

    private fun buildFileTypeClause(fileType: SearchFileType): String? {
        return when (fileType) {
            SearchFileType.ALL -> null
            SearchFileType.FOLDERS -> "$COL_IS_DIR = 1"
            SearchFileType.ARCHIVES -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('zip','7z','rar','tar','gz','xz','bz2','zst','iso','tgz','tbz2','txz','cbz','cbr')"
            SearchFileType.APKS -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('apk','apks','xapk','apkm')"
            SearchFileType.IMAGES -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('jpg','jpeg','png','webp','gif','bmp','heic','heif','avif','svg')"
            SearchFileType.VIDEOS -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('mp4','mkv','webm','mov','avi','3gp','m4v','flv')"
            SearchFileType.AUDIO -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('mp3','m4a','wav','flac','ogg','opus','aac','wma')"
            SearchFileType.DOCUMENTS -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('pdf','doc','docx','xls','xlsx','ppt','pptx','txt','md','rtf','csv')"
            SearchFileType.CODE -> "$COL_IS_DIR = 0 AND $COL_EXT IN ('kt','java','py','js','ts','tsx','jsx','json','xml','html','htm','css','rs','c','cpp','h','go','sh','yaml','yml','toml','gradle','sql','md')"
        }
    }

    private fun flushUpserts(
        db: SQLiteDatabase,
        entries: MutableList<ContentValues>,
        dirStates: MutableList<Pair<String, Long>>
    ) {
        db.beginTransaction()
        try {
            for (cv in entries) {
                db.insertWithOnConflict(TABLE_ENTRIES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for ((path, mod) in dirStates) {
                val dv = ContentValues(2).apply {
                    put(COL_PATH, path)
                    put(COL_LAST_MOD, mod)
                }
                db.insertWithOnConflict(TABLE_DIRS, null, dv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            entries.clear()
            dirStates.clear()
        }
    }

    private fun purgeDeletedChildren(db: SQLiteDatabase, dirPath: String, liveChildPaths: Set<String>) {
        val toDelete = ArrayList<String>()
        db.rawQuery(
            "SELECT $COL_PATH FROM $TABLE_ENTRIES WHERE $COL_PARENT = ?",
            arrayOf(dirPath)
        ).use { c ->
            while (c.moveToNext()) {
                val p = c.getString(0)
                if (p !in liveChildPaths) toDelete.add(p)
            }
        }
        if (toDelete.isEmpty()) return
        db.beginTransaction()
        try {
            for (p in toDelete) {
                db.delete(TABLE_ENTRIES, "$COL_PATH = ?", arrayOf(p))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun loadDirTimestamps(db: SQLiteDatabase): HashMap<String, Long> {
        val map = HashMap<String, Long>()
        db.rawQuery("SELECT $COL_PATH, $COL_LAST_MOD FROM $TABLE_DIRS", null).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getLong(1)
            }
        }
        return map
    }

    private fun countTable(db: SQLiteDatabase, table: String): Int {
        return runCatching {
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }.getOrDefault(0)
    }

    private fun readMetaLong(db: SQLiteDatabase, key: String): Long {
        return runCatching {
            db.rawQuery("SELECT value FROM $TABLE_META WHERE key = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            }
        }.getOrDefault(0L)
    }

    private fun writeMetaLong(db: SQLiteDatabase, key: String, value: Long) {
        val cv = ContentValues(2).apply {
            put("key", key)
            put("value", value)
        }
        db.insertWithOnConflict(TABLE_META, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun escapeLike(raw: String): String =
        raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun isTrashPath(name: String): Boolean = name == ".arca_trash"

    private fun isSymlink(file: File): Boolean =
        runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private fun canonicalOrAbsolute(file: File): String =
        runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)

    private class IndexDbHelper(context: Context) :
        SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE $TABLE_ENTRIES (
                    $COL_PATH TEXT PRIMARY KEY,
                    $COL_NAME TEXT NOT NULL,
                    $COL_NAME_LOWER TEXT NOT NULL,
                    $COL_PARENT TEXT NOT NULL,
                    $COL_IS_DIR INTEGER NOT NULL,
                    $COL_SIZE INTEGER NOT NULL,
                    $COL_LAST_MOD INTEGER NOT NULL,
                    $COL_EXT TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX idx_entries_name_lower ON $TABLE_ENTRIES($COL_NAME_LOWER)")
            db.execSQL("CREATE INDEX idx_entries_parent ON $TABLE_ENTRIES($COL_PARENT)")
            db.execSQL("CREATE INDEX idx_entries_ext ON $TABLE_ENTRIES($COL_EXT)")

            db.execSQL(
                """
                CREATE TABLE $TABLE_DIRS (
                    $COL_PATH TEXT PRIMARY KEY,
                    $COL_LAST_MOD INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE $TABLE_META (
                    key TEXT PRIMARY KEY,
                    value INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_ENTRIES")
            db.execSQL("DROP TABLE IF EXISTS $TABLE_DIRS")
            db.execSQL("DROP TABLE IF EXISTS $TABLE_META")
            onCreate(db)
        }
    }

    companion object {
        private const val DB_NAME = "arca_search_index.db"
        private const val DB_VERSION = 1
        private const val BATCH_SIZE = 250

        private const val TABLE_ENTRIES = "entries"
        private const val TABLE_DIRS = "dir_state"
        private const val TABLE_META = "meta"

        private const val META_LAST_INDEXED = "last_indexed_ms"

        private const val COL_PATH = "path"
        private const val COL_NAME = "name"
        private const val COL_NAME_LOWER = "name_lower"
        private const val COL_PARENT = "parent_path"
        private const val COL_IS_DIR = "is_dir"
        private const val COL_SIZE = "size"
        private const val COL_LAST_MOD = "last_modified"
        private const val COL_EXT = "extension"
    }
}
