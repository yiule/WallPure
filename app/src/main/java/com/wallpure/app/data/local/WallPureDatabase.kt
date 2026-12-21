package com.wallpure.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.wallpure.app.data.model.ThumbsDto
import com.wallpure.app.data.model.WallpaperDto
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BookmarkEntry(
    val wallpaper: WallpaperDto,
    val folder: String = "默认",
    val addedAt: Long = System.currentTimeMillis()
)

data class FollowedUser(
    val username: String,
    val note: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

class WallPureDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE bookmarks (
                id TEXT PRIMARY KEY,
                folder TEXT NOT NULL DEFAULT '默认',
                url TEXT NOT NULL,
                short_url TEXT NOT NULL,
                path TEXT NOT NULL,
                thumb_large TEXT NOT NULL,
                thumb_original TEXT NOT NULL,
                resolution TEXT NOT NULL,
                dimension_x INTEGER NOT NULL,
                dimension_y INTEGER NOT NULL,
                ratio TEXT NOT NULL,
                file_size INTEGER NOT NULL,
                file_type TEXT NOT NULL,
                purity TEXT NOT NULL,
                category TEXT NOT NULL,
                views INTEGER NOT NULL,
                favorites INTEGER NOT NULL,
                colors_json TEXT NOT NULL,
                tags_text TEXT NOT NULL,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE search_history (
                query TEXT PRIMARY KEY,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE followed_users (
                username TEXT PRIMARY KEY,
                note TEXT NOT NULL DEFAULT '',
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE downloads (
                id TEXT PRIMARY KEY,
                file_uri TEXT NOT NULL,
                downloaded_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        private const val DB_NAME = "wallpure.db"
        private const val DB_VERSION = 1
    }
}

class LocalRepository(context: Context) {
    private val dbHelper = WallPureDatabase(context.applicationContext)
    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _bookmarks = MutableStateFlow<List<BookmarkEntry>>(emptyList())
    val bookmarksFlow: StateFlow<List<BookmarkEntry>> = _bookmarks.asStateFlow()

    private val _bookmarkIds = MutableStateFlow<Set<String>>(emptySet())
    val bookmarkIdsFlow: StateFlow<Set<String>> = _bookmarkIds.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistoryFlow: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _followedUsers = MutableStateFlow<List<FollowedUser>>(emptyList())
    val followedUsersFlow: StateFlow<List<FollowedUser>> = _followedUsers.asStateFlow()

    private val _downloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadedIdsFlow: StateFlow<Set<String>> = _downloadedIds.asStateFlow()

    init {
        scope.launch {
            runCatching { reloadAll() }
        }
    }

    private suspend fun reloadAll() = withContext(Dispatchers.IO) {
        loadBookmarksInternal()
        loadSearchHistoryInternal()
        loadFollowedUsersInternal()
        loadDownloadsInternal()
    }

    private fun loadBookmarksInternal() {
        val list = mutableListOf<BookmarkEntry>()
        val db = dbHelper.readableDatabase
        db.rawQuery("SELECT * FROM bookmarks ORDER BY added_at DESC", null).use { c ->
            while (c.moveToNext()) {
                val colorsJson = c.getString(c.getColumnIndexOrThrow("colors_json"))
                val colors = runCatching { json.decodeFromString<List<String>>(colorsJson) }.getOrDefault(emptyList())
                val wp = WallpaperDto(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    url = c.getString(c.getColumnIndexOrThrow("url")),
                    shortUrl = c.getString(c.getColumnIndexOrThrow("short_url")),
                    path = c.getString(c.getColumnIndexOrThrow("path")),
                    thumbs = ThumbsDto(
                        large = c.getString(c.getColumnIndexOrThrow("thumb_large")),
                        original = c.getString(c.getColumnIndexOrThrow("thumb_original")),
                        small = c.getString(c.getColumnIndexOrThrow("thumb_large"))
                    ),
                    resolution = c.getString(c.getColumnIndexOrThrow("resolution")),
                    dimensionX = c.getInt(c.getColumnIndexOrThrow("dimension_x")),
                    dimensionY = c.getInt(c.getColumnIndexOrThrow("dimension_y")),
                    ratio = c.getString(c.getColumnIndexOrThrow("ratio")),
                    fileSize = c.getLong(c.getColumnIndexOrThrow("file_size")),
                    fileType = c.getString(c.getColumnIndexOrThrow("file_type")),
                    purity = c.getString(c.getColumnIndexOrThrow("purity")),
                    category = c.getString(c.getColumnIndexOrThrow("category")),
                    views = c.getInt(c.getColumnIndexOrThrow("views")),
                    favorites = c.getInt(c.getColumnIndexOrThrow("favorites")),
                    colors = colors
                )
                list += BookmarkEntry(
                    wallpaper = wp,
                    folder = c.getString(c.getColumnIndexOrThrow("folder")),
                    addedAt = c.getLong(c.getColumnIndexOrThrow("added_at"))
                )
            }
        }
        _bookmarks.value = list
        _bookmarkIds.value = list.mapTo(mutableSetOf()) { it.wallpaper.id }
    }

    private fun loadSearchHistoryInternal() {
        val list = mutableListOf<String>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT query FROM search_history ORDER BY updated_at DESC LIMIT 30",
            null
        ).use { c ->
            while (c.moveToNext()) list += c.getString(0)
        }
        _searchHistory.value = list
    }

    private fun loadFollowedUsersInternal() {
        val list = mutableListOf<FollowedUser>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT username, note, added_at FROM followed_users ORDER BY added_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list += FollowedUser(
                    username = c.getString(0),
                    note = c.getString(1),
                    addedAt = c.getLong(2)
                )
            }
        }
        _followedUsers.value = list
    }

    private fun loadDownloadsInternal() {
        val ids = mutableSetOf<String>()
        dbHelper.readableDatabase.rawQuery("SELECT id FROM downloads", null).use { c ->
            while (c.moveToNext()) ids += c.getString(0)
        }
        _downloadedIds.value = ids
    }

    suspend fun toggleBookmark(wallpaper: WallpaperDto, folder: String = "默认"): Boolean =
        withContext(Dispatchers.IO) {
            val isSaved = _bookmarkIds.value.contains(wallpaper.id)
            if (isSaved) {
                dbHelper.writableDatabase.delete("bookmarks", "id = ?", arrayOf(wallpaper.id))
            } else {
                insertBookmarkInternal(wallpaper, folder, System.currentTimeMillis())
            }
            loadBookmarksInternal()
            !isSaved
        }

    suspend fun addBookmarks(wallpapers: List<WallpaperDto>, folder: String = "默认") =
        withContext(Dispatchers.IO) {
            val db = dbHelper.writableDatabase
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                wallpapers.forEachIndexed { idx, wp ->
                    insertBookmarkInternal(wp, folder, now + idx)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            loadBookmarksInternal()
        }

    suspend fun removeBookmark(id: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("bookmarks", "id = ?", arrayOf(id))
        loadBookmarksInternal()
    }

    suspend fun updateBookmarkFolder(id: String, folder: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("folder", folder.trim().ifEmpty { "默认" }) }
        dbHelper.writableDatabase.update("bookmarks", cv, "id = ?", arrayOf(id))
        loadBookmarksInternal()
    }

    suspend fun clearBookmarks() = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("bookmarks", null, null)
        loadBookmarksInternal()
    }

    private fun insertBookmarkInternal(wp: WallpaperDto, folder: String, addedAt: Long) {
        val tagsText = wp.tags.joinToString(",") { it.name }
        val cv = ContentValues().apply {
            put("id", wp.id)
            put("folder", folder.trim().ifEmpty { "默认" })
            put("url", wp.url)
            put("short_url", wp.shortUrl)
            put("path", wp.path)
            put("thumb_large", wp.thumbs.large)
            put("thumb_original", wp.thumbs.original)
            put("resolution", wp.resolution)
            put("dimension_x", wp.dimensionX)
            put("dimension_y", wp.dimensionY)
            put("ratio", wp.ratio)
            put("file_size", wp.fileSize)
            put("file_type", wp.fileType)
            put("purity", wp.purity)
            put("category", wp.category)
            put("views", wp.views)
            put("favorites", wp.favorites)
            put("colors_json", json.encodeToString(wp.colors))
            put("tags_text", tagsText)
            put("added_at", addedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict("bookmarks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun exportBookmarksJson(): String = withContext(Dispatchers.IO) {
        json.encodeToString(_bookmarks.value)
    }

    suspend fun importBookmarksJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val parsed = json.decodeFromString<List<BookmarkEntry>>(rawJson)
        val existingIds = _bookmarkIds.value
        val newOnes = parsed.filter { it.wallpaper.id.isNotBlank() && it.wallpaper.id !in existingIds }
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            newOnes.forEach { entry ->
                insertBookmarkInternal(entry.wallpaper, entry.folder, entry.addedAt)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        loadBookmarksInternal()
        newOnes.size
    }

    suspend fun addSearchHistory(query: String) = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext
        val cv = ContentValues().apply {
            put("query", trimmed)
            put("updated_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        loadSearchHistoryInternal()
    }

    suspend fun removeSearchHistory(query: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("search_history", "query = ?", arrayOf(query))
        loadSearchHistoryInternal()
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("search_history", null, null)
        loadSearchHistoryInternal()
    }

    suspend fun addFollowedUser(username: String, note: String = "") = withContext(Dispatchers.IO) {
        val clean = username.trim()
        if (clean.isEmpty()) return@withContext
        val cv = ContentValues().apply {
            put("username", clean)
            put("note", note.trim())
            put("added_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.insertWithOnConflict("followed_users", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        loadFollowedUsersInternal()
    }

    suspend fun removeFollowedUser(username: String) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("followed_users", "username = ?", arrayOf(username))
        loadFollowedUsersInternal()
    }

    suspend fun markDownloaded(id: String, fileUri: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", id)
            put("file_uri", fileUri)
            put("downloaded_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.insertWithOnConflict("downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        loadDownloadsInternal()
    }
}
