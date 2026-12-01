// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.search.android

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Environment
import helium314.keyboard.latin.search.core.ParsedQuery
import helium314.keyboard.latin.search.core.SearchRanker
import helium314.keyboard.latin.search.core.SearchResultItem
import helium314.keyboard.latin.search.core.SearchSource
import java.io.File
import java.util.Locale

data class IndexedFileEntry(
    val path: String,
    val name: String,
    val displayParent: String,
    val ext: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val isFolder: Boolean,
)

/**
 * Everything-style on-device file & folder index over external storage (/storage/emulated/0),
 * persisted in a local SQLite cache for instant startup and refreshed on demand or after 5 minutes.
 */
object LocalFileIndexer {
    private const val STALE_MS = 5 * 60_000L
    private const val MAX_ENTRIES = 100_000
    private const val MAX_DEPTH = 16
    private const val DB_FILE_NAME = "local_file_index.db"

    private val SKIP_DIR_NAMES = setOf(
        ".thumbnails",
        ".trash",
        ".Trash",
        ".git",
        "cache",
        "Cache",
        "lost+found",
    )

    private val indexLock = Any()

    @Volatile
    private var cachedEntries: List<IndexedFileEntry> = emptyList()

    @Volatile
    private var lastIndexedAtMillis: Long = 0L

    @Volatile
    private var indexingNow: Boolean = false

    fun indexedCount(): Int = cachedEntries.size

    fun isIndexing(): Boolean = indexingNow

    fun ensureIndexed(context: Context, forceRefresh: Boolean = false) {
        if (!StorageAccess.hasFullStorageAccess(context)) return

        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedEntries.isNotEmpty() && (now - lastIndexedAtMillis) < STALE_MS) {
            return
        }

        synchronized(indexLock) {
            val currentNow = System.currentTimeMillis()
            if (!forceRefresh && cachedEntries.isEmpty()) {
                val loaded = loadFromDb(appCtx)
                if (loaded.first.isNotEmpty()) {
                    cachedEntries = loaded.first
                    lastIndexedAtMillis = loaded.second
                    if ((currentNow - loaded.second) < STALE_MS) return
                }
            }
            if (!forceRefresh && cachedEntries.isNotEmpty() && (currentNow - lastIndexedAtMillis) < STALE_MS) {
                return
            }

            indexingNow = true
            try {
                val walked = walkExternalStorage()
                cachedEntries = walked
                lastIndexedAtMillis = System.currentTimeMillis()
                saveToDb(appCtx, walked, lastIndexedAtMillis)
            } finally {
                indexingNow = false
            }
        }
    }

    fun search(parsed: ParsedQuery, limit: Int): List<SearchResultItem> {
        val snapshot = cachedEntries
        if (snapshot.isEmpty()) return emptyList()

        val matches = ArrayList<SearchResultItem>(minOf(limit * 3, 200))
        val scanCap = maxOf(limit * 4, 200)
        for (entry in snapshot) {
            if (!parsed.matches(entry.name, entry.displayParent, extension = entry.ext)) continue
            matches.add(
                SearchResultItem(
                    id = "file:${entry.path}",
                    title = entry.name,
                    subtitle = buildSubtitle(entry),
                    insertText = entry.name,
                    uriOrPath = entry.path,
                    source = SearchSource.FILES,
                    sizeBytes = entry.sizeBytes,
                    modifiedAtMillis = entry.modifiedAtMillis,
                    isFolder = entry.isFolder,
                ),
            )
            if (parsed.isEmpty && matches.size >= scanCap) break
        }
        return SearchRanker.rank(matches, parsed, limit)
    }

    private fun walkExternalStorage(): List<IndexedFileEntry> {
        @Suppress("DEPRECATION")
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        if (!root.exists() || !root.isDirectory) return emptyList()

        val rootPath = root.absolutePath.trimEnd('/')
        val results = ArrayList<IndexedFileEntry>(4096)
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.addLast(root to 0)

        while (stack.isNotEmpty() && results.size < MAX_ENTRIES) {
            val (dir, depth) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (results.size >= MAX_ENTRIES) break
                val name = child.name
                if (name.isEmpty()) continue

                val isDir = child.isDirectory
                val absPath = child.absolutePath
                val parentPath = child.parent.orEmpty()
                val relParent = toRelativeParent(parentPath, rootPath)

                if (isDir) {
                    if (shouldSkipDirectory(name, absPath, rootPath)) continue
                    results.add(
                        IndexedFileEntry(
                            path = absPath,
                            name = name,
                            displayParent = relParent,
                            ext = "",
                            sizeBytes = -1L,
                            modifiedAtMillis = child.lastModified(),
                            isFolder = true,
                        ),
                    )
                    if (depth + 1 < MAX_DEPTH) {
                        stack.addLast(child to (depth + 1))
                    }
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    results.add(
                        IndexedFileEntry(
                            path = absPath,
                            name = name,
                            displayParent = relParent,
                            ext = ext,
                            sizeBytes = child.length(),
                            modifiedAtMillis = child.lastModified(),
                            isFolder = false,
                        ),
                    )
                }
            }
        }
        // Keep newest modified files first so empty browse surfaces recent files immediately
        results.sortByDescending { it.modifiedAtMillis }
        return results
    }

    private fun shouldSkipDirectory(name: String, absPath: String, rootPath: String): Boolean {
        if (name in SKIP_DIR_NAMES) return true
        val rel = if (absPath.startsWith(rootPath)) {
            absPath.substring(rootPath.length).trimStart('/')
        } else {
            absPath
        }
        return rel.equals("Android/data", ignoreCase = true) ||
            rel.equals("Android/obb", ignoreCase = true) ||
            rel.startsWith("Android/data/", ignoreCase = true) ||
            rel.startsWith("Android/obb/", ignoreCase = true)
    }

    private fun toRelativeParent(parentPath: String, rootPath: String): String {
        if (parentPath == rootPath || parentPath.isEmpty()) return "/"
        return if (parentPath.startsWith("$rootPath/")) {
            parentPath.substring(rootPath.length + 1)
        } else {
            parentPath
        }
    }

    private fun buildSubtitle(entry: IndexedFileEntry): String {
        if (entry.isFolder || entry.sizeBytes < 0L) return entry.displayParent
        val sizeStr = formatFileSize(entry.sizeBytes)
        return "${entry.displayParent} • $sizeStr"
    }

    private fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    private fun openDb(context: Context): IndexDbHelper {
        val dir = File(context.noBackupFilesDir, "mindful")
        if (!dir.exists()) dir.mkdirs()
        return IndexDbHelper(context, File(dir, DB_FILE_NAME).absolutePath)
    }

    private fun loadFromDb(context: Context): Pair<List<IndexedFileEntry>, Long> {
        return runCatching {
            openDb(context).use { helper ->
                val db = helper.readableDatabase
                var updatedAt = 0L
                db.rawQuery("SELECT value FROM meta WHERE key = 'updated_at'", null).use { mc ->
                    if (mc.moveToFirst()) updatedAt = mc.getString(0).toLongOrNull() ?: 0L
                }
                val list = ArrayList<IndexedFileEntry>(1024)
                db.rawQuery(
                    "SELECT path, name, parent, ext, size, mtime, is_dir FROM entries ORDER BY mtime DESC",
                    null,
                ).use { c ->
                    while (c.moveToNext()) {
                        list.add(
                            IndexedFileEntry(
                                path = c.getString(0),
                                name = c.getString(1),
                                displayParent = c.getString(2),
                                ext = c.getString(3),
                                sizeBytes = c.getLong(4),
                                modifiedAtMillis = c.getLong(5),
                                isFolder = c.getInt(6) != 0,
                            ),
                        )
                    }
                }
                list to updatedAt
            }
        }.getOrDefault(emptyList<IndexedFileEntry>() to 0L)
    }

    private fun saveToDb(context: Context, entries: List<IndexedFileEntry>, timestamp: Long) {
        runCatching {
            openDb(context).use { helper ->
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    db.execSQL("DELETE FROM entries")
                    val stmt = db.compileStatement(
                        "INSERT OR REPLACE INTO entries(path, name, parent, ext, size, mtime, is_dir) VALUES(?,?,?,?,?,?,?)",
                    )
                    for (e in entries) {
                        stmt.clearBindings()
                        stmt.bindString(1, e.path)
                        stmt.bindString(2, e.name)
                        stmt.bindString(3, e.displayParent)
                        stmt.bindString(4, e.ext)
                        stmt.bindLong(5, e.sizeBytes)
                        stmt.bindLong(6, e.modifiedAtMillis)
                        stmt.bindLong(7, if (e.isFolder) 1L else 0L)
                        stmt.executeInsert()
                    }
                    db.execSQL(
                        "INSERT OR REPLACE INTO meta(key, value) VALUES('updated_at', ?)",
                        arrayOf(timestamp.toString()),
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
    }

    private class IndexDbHelper(context: Context, path: String) : SQLiteOpenHelper(context, path, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS entries(" +
                    "path TEXT PRIMARY KEY, " +
                    "name TEXT NOT NULL, " +
                    "parent TEXT NOT NULL, " +
                    "ext TEXT NOT NULL, " +
                    "size INTEGER NOT NULL, " +
                    "mtime INTEGER NOT NULL, " +
                    "is_dir INTEGER NOT NULL)",
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
