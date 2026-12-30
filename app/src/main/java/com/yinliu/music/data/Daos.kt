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

    @Query("DELETE FROM songs WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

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

    @Query("DELETE FROM queue_items WHERE songUri IN (:songUris)")
    suspend fun deleteBySongUris(songUris: List<String>)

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

    @Query("SELECT * FROM playback_history ORDER BY playedAt ASC, id ASC")
    suspend fun getAll(): List<PlaybackHistoryEntity>

    @Insert
    suspend fun insert(history: PlaybackHistoryEntity): Long

    @Query("UPDATE playback_history SET title = :title, artist = :artist, album = :album WHERE songUri = :songUri")
    suspend fun updateTags(songUri: String, title: String, artist: String, album: String)

    @Query("DELETE FROM playback_history")
    suspend fun clear()
}

@Dao
interface ListeningNotesDao {
    @Query("SELECT * FROM monthly_listening_notes ORDER BY year DESC, month DESC")
    fun observeMonthly(): Flow<List<MonthlyNoteEntity>>

    @Query("SELECT * FROM yearly_listening_notes ORDER BY year DESC")
    fun observeYearly(): Flow<List<YearlyNoteEntity>>

    @Query("SELECT * FROM monthly_listening_notes ORDER BY year ASC, month ASC")
    suspend fun getAllMonthly(): List<MonthlyNoteEntity>

    @Query("SELECT * FROM yearly_listening_notes ORDER BY year ASC")
    suspend fun getAllYearly(): List<YearlyNoteEntity>

    /** 用原始历史精确重建一个本地自然月，重复调用幂等，不会漏计或双计同一事件。 */
    @Query(
        """
        INSERT OR REPLACE INTO monthly_listening_notes(year, month, playCount, uniqueTracks, uniqueArtists, updatedAt)
        SELECT CAST(strftime('%Y', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
               CAST(strftime('%m', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
               COUNT(*), COUNT(DISTINCT songUri), COUNT(DISTINCT artist), :updatedAt
        FROM playback_history
        WHERE playedAt >= :fromMillis AND playedAt < :toMillis
        GROUP BY 1, 2
        """
    )
    suspend fun rebuildMonth(fromMillis: Long, toMillis: Long, updatedAt: Long)

    /** 用原始历史精确重建一个本地自然年；只保留实际有播放的年份。 */
    @Query(
        """
        INSERT OR REPLACE INTO yearly_listening_notes(year, playCount, activeMonths, updatedAt)
        SELECT CAST(strftime('%Y', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
               COUNT(*), COUNT(DISTINCT CAST(strftime('%m', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER)),
               :updatedAt
        FROM playback_history
        WHERE playedAt >= :fromMillis AND playedAt < :toMillis
        GROUP BY 1
        """
    )
    suspend fun rebuildYear(fromMillis: Long, toMillis: Long, updatedAt: Long)

    @Query("DELETE FROM monthly_listening_notes")
    suspend fun clearMonthly()

    @Query("DELETE FROM yearly_listening_notes")
    suspend fun clearYearly()
}

@Dao
interface AnalysisReportDao {
    @Query("SELECT * FROM analysis_reports ORDER BY generatedAt DESC, id DESC")
    fun observeAll(): Flow<List<AnalysisReportEntity>>

    @Query("SELECT * FROM analysis_reports ORDER BY generatedAt DESC, id DESC")
    suspend fun getAll(): List<AnalysisReportEntity>

    @Query("SELECT * FROM analysis_reports WHERE id = :id LIMIT 1")
    suspend fun get(id: Long): AnalysisReportEntity?

    @Insert
    suspend fun insert(report: AnalysisReportEntity): Long

    @Query("DELETE FROM analysis_reports WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface TagCandidateDao {
    @Query("SELECT * FROM tag_candidates ORDER BY CASE status WHEN 'PENDING' THEN 0 WHEN 'FAILED' THEN 1 WHEN 'APPLIED' THEN 2 ELSE 3 END, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<TagCandidateEntity>>

    @Query("SELECT * FROM tag_candidates ORDER BY createdAt DESC, id DESC")
    suspend fun getAll(): List<TagCandidateEntity>

    @Query("SELECT * FROM tag_candidates WHERE id = :id LIMIT 1")
    suspend fun get(id: Long): TagCandidateEntity?

    @Insert
    suspend fun insert(candidate: TagCandidateEntity): Long

    @Insert
    suspend fun insertAll(candidates: List<TagCandidateEntity>): List<Long>

    @Update
    suspend fun update(candidate: TagCandidateEntity)

    @Query("UPDATE tag_candidates SET status = :status, errorMessage = :error, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, error: String, now: Long)

    @Query("DELETE FROM tag_candidates WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM tag_candidates WHERE songUri IN (:songUris)")
    suspend fun deleteBySongUris(songUris: List<String>)
}

@Dao
interface TagBackupDao {
    @Query("SELECT * FROM tag_edit_backups WHERE undone = 0 ORDER BY appliedAt DESC, id DESC")
    fun observeActive(): Flow<List<TagEditBackupEntity>>

    @Query("SELECT * FROM tag_edit_backups WHERE undone = 0 ORDER BY appliedAt DESC, id DESC LIMIT 1")
    suspend fun latestActive(): TagEditBackupEntity?

    @Query("SELECT * FROM tag_edit_backups WHERE operationId = :operationId AND undone = 0 ORDER BY id ASC")
    suspend fun activeForOperation(operationId: String): List<TagEditBackupEntity>

    @Insert
    suspend fun insert(backup: TagEditBackupEntity): Long

    @Query("UPDATE tag_edit_backups SET undone = 1, undoneAt = :now WHERE id = :id")
    suspend fun markUndone(id: Long, now: Long)

    @Query("DELETE FROM tag_edit_backups WHERE songUri IN (:songUris)")
    suspend fun deleteBySongUris(songUris: List<String>)
}
