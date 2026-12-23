package com.yinliu.music.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE, artist COLLATE NOCASE")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs")
    suspend fun getAll(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE uri = :uri LIMIT 1")
    suspend fun get(uri: String): SongEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE source = 'MediaStore'")
    suspend fun deleteScanned()

    @Query("UPDATE songs SET title = :title, artist = :artist, album = :album WHERE uri = :uri")
    suspend fun updateTags(uri: String, title: String, artist: String, album: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists")
    suspend fun getAll(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun get(id: Long): PlaylistEntity?

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: Long, name: String, now: Long)

    @Query("UPDATE playlists SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observe(playlistId: Long): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun get(playlistId: Long): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items ORDER BY playlistId ASC, position ASC")
    fun observeAll(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items")
    fun observeEveryItem(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items")
    suspend fun getAll(): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE id = :id")
    suspend fun getItem(id: Long): QueueItemEntity?

    @Query("SELECT * FROM queue_items WHERE songUri = :songUri ORDER BY id ASC LIMIT 1")
    suspend fun firstOccurrence(songUri: String): QueueItemEntity?

    @Insert
    suspend fun insert(item: QueueItemEntity): Long

    @Update
    suspend fun updateAll(items: List<QueueItemEntity>)

    @Query("DELETE FROM queue_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM queue_items WHERE playlistId = :playlistId")
    suspend fun deleteByPlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM queue_items WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: Long): Int
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY playedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PlaybackHistoryEntity>>

    /** 全量记录，供日/月/年听歌统计使用；与只保留近 300 条的列表页分离。 */
    @Query("SELECT * FROM playback_history ORDER BY playedAt ASC, id ASC")
    fun observeAll(): Flow<List<PlaybackHistoryEntity>>

    @Insert
    suspend fun insert(history: PlaybackHistoryEntity): Long

    @Query("UPDATE playback_history SET title = :title, artist = :artist, album = :album WHERE songUri = :songUri")
    suspend fun updateTags(songUri: String, title: String, artist: String, album: String)

    @Query("DELETE FROM playback_history")
    suspend fun clear()
}
