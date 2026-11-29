package com.example.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["url"], unique = true)]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folder: String = "General",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "history",
    indices = [Index(value = ["visitedAt"])]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long = -1L,
    val downloadManagerId: Long = -1L,
    val status: String = "Queued",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "site_permissions",
    primaryKeys = ["origin", "permissionType"]
)
data class SitePermissionEntity(
    val origin: String,
    val permissionType: String,
    val granted: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitedAt DESC LIMIT 100")
    fun search(query: String): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status WHERE downloadManagerId = :dmId")
    suspend fun updateStatusByManagerId(dmId: Long, status: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface SitePermissionDao {
    @Query("SELECT * FROM site_permissions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SitePermissionEntity>>

    @Query("SELECT * FROM site_permissions WHERE origin = :origin AND permissionType = :permissionType LIMIT 1")
    suspend fun find(origin: String, permissionType: String): SitePermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SitePermissionEntity)

    @Query("DELETE FROM site_permissions WHERE origin = :origin AND permissionType = :permissionType")
    suspend fun delete(origin: String, permissionType: String)

    @Query("DELETE FROM site_permissions")
    suspend fun clearAll()
}

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        SitePermissionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun sitePermissionDao(): SitePermissionDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "prism_browser.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class BrowserStorage(private val database: BrowserDatabase) {
    val bookmarks: Flow<List<BookmarkEntity>> by lazy { database.bookmarkDao().observeAll() }
    val history: Flow<List<HistoryEntity>> by lazy { database.historyDao().observeRecent() }
    val downloads: Flow<List<DownloadEntity>> by lazy { database.downloadDao().observeAll() }
    val sitePermissions: Flow<List<SitePermissionEntity>> by lazy { database.sitePermissionDao().observeAll() }

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = database.bookmarkDao().findByUrl(url)
        return if (existing != null) {
            database.bookmarkDao().deleteByUrl(url)
            false
        } else {
            database.bookmarkDao().upsert(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = url
                )
            )
            true
        }
    }

    suspend fun deleteBookmark(id: Long) = database.bookmarkDao().deleteById(id)

    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("prism://") || url == "about:blank") return
        database.historyDao().insert(
            HistoryEntity(
                title = title.ifBlank { url },
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = database.historyDao().deleteById(id)

    suspend fun clearHistory() = database.historyDao().clearAll()

    suspend fun recordDownload(download: DownloadEntity): Long =
        database.downloadDao().insert(download)

    suspend fun updateDownloadStatus(downloadManagerId: Long, status: String) =
        database.downloadDao().updateStatusByManagerId(downloadManagerId, status)

    suspend fun deleteDownload(id: Long) = database.downloadDao().deleteById(id)

    suspend fun clearDownloads() = database.downloadDao().clearAll()

    suspend fun saveSitePermission(origin: String, permissionType: String, granted: Boolean) {
        database.sitePermissionDao().upsert(
            SitePermissionEntity(
                origin = origin,
                permissionType = permissionType,
                granted = granted,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getSitePermission(origin: String, permissionType: String): SitePermissionEntity? =
        database.sitePermissionDao().find(origin, permissionType)

    suspend fun revokeSitePermission(origin: String, permissionType: String) =
        database.sitePermissionDao().delete(origin, permissionType)

    suspend fun clearAllSitePermissions() = database.sitePermissionDao().clearAll()

    suspend fun clearCookies() = withContext(Dispatchers.Main) {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
    }

    suspend fun clearWebStorage() = withContext(Dispatchers.Main) {
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
    }

    suspend fun clearCache(activeWebViews: Collection<WebView>) = withContext(Dispatchers.Main) {
        activeWebViews.forEach { webView ->
            runCatching { webView.clearCache(true) }
        }
    }
}
