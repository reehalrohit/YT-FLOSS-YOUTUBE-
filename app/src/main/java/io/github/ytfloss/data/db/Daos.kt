package io.github.ytfloss.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT 100")
    fun observeAll(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE positionMs > 5000 ORDER BY watchedAt DESC LIMIT 20")
    fun observeContinueWatching(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT COUNT(*) FROM watch_history")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getById(videoId: String): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Query("UPDATE watch_history SET positionMs = :positionMs, watchedAt = :watchedAt WHERE videoId = :videoId")
    suspend fun updatePosition(videoId: String, positionMs: Long, watchedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteById(videoId: String)

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    suspend fun getAllSnapshot(): List<WatchHistoryEntity>

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC")
    suspend fun getAllSnapshot(): List<SubscriptionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelUrl = :channelUrl)")
    fun observeIsSubscribed(channelUrl: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sub: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE channelUrl = :channelUrl")
    suspend fun delete(channelUrl: String)
}

@Dao
interface SavedVideoDao {
    @Query("SELECT * FROM saved_videos WHERE bucket = :bucket ORDER BY savedAt DESC")
    fun observeBucket(bucket: String): Flow<List<SavedVideoEntity>>

    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    suspend fun getAllSnapshot(): List<SavedVideoEntity>

    @Query("SELECT COUNT(*) FROM saved_videos WHERE bucket = :bucket")
    fun observeBucketCount(bucket: String): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_videos WHERE videoId = :videoId AND bucket = :bucket)")
    fun observeIsSaved(videoId: String, bucket: String): Flow<Boolean>

    @Query("SELECT * FROM saved_videos WHERE videoId = :videoId AND bucket = :bucket LIMIT 1")
    suspend fun find(videoId: String, bucket: String): SavedVideoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SavedVideoEntity)

    @Query("DELETE FROM saved_videos WHERE videoId = :videoId AND bucket = :bucket")
    suspend fun delete(videoId: String, bucket: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getPlaylistsSnapshot(): List<PlaylistEntity>

    @Query("SELECT COUNT(*) FROM playlists")
    fun observePlaylistCount(): Flow<Int>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    fun observeItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    suspend fun getItemsSnapshot(playlistId: Long): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeItem(playlistId: Long, videoId: String)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT COUNT(*) FROM downloads")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress, etaSeconds = :etaSeconds, outputPath = :outputPath, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateState(
        id: String,
        status: String,
        progress: Float,
        etaSeconds: Long,
        outputPath: String?,
        errorMessage: String?,
    )

    @Query("UPDATE downloads SET engine = :engine WHERE id = :id")
    suspend fun updateEngine(id: String, engine: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 20")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}
