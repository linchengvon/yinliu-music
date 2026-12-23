package com.yinliu.music.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import com.yinliu.music.domain.QueueLogic
import com.yinliu.music.domain.MonthKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

data class EditOutcome(val tags: Mp3Tags, val mediaStoreSynced: Boolean)

@Singleton
class MusicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MusicDatabase
) {
    private val songDao = db.songDao()
    private val playlistDao = db.playlistDao()
    private val queueDao = db.queueDao()
    private val historyDao = db.historyDao()
    private val notesDao = db.notesDao()
    private val reportDao = db.reportDao()
    private val scanner = MediaScanner(context)
    private val prefs = context.getSharedPreferences("yinliu_player", Context.MODE_PRIVATE)
    private val _activePlaylistId = MutableStateFlow(prefs.getLong(KEY_ACTIVE_PLAYLIST, -1L).takeIf { it > 0 })
    val activePlaylistId: StateFlow<Long?> = _activePlaylistId

    val songs: Flow<List<SongEntity>> = songDao.observeAll()
    val history: Flow<List<PlaybackHistoryEntity>> = historyDao.observeRecent(300)
    /** 统计用全量记录，不受历史页面 300 条上限截断。 */
    val allHistory: Flow<List<PlaybackHistoryEntity>> = historyDao.observeAll()
    val monthlyNotes: Flow<List<MonthlyNoteEntity>> = notesDao.observeMonthly()
    val yearlyNotes: Flow<List<YearlyNoteEntity>> = notesDao.observeYearly()
    val analysisReports: Flow<List<AnalysisReportEntity>> = reportDao.observeAll()

    val playlistSummaries: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observeAll(), queueDao.observeEveryItem(), songDao.observeAll()
    ) { playlists, items, songs ->
        val songMap = songs.associateBy { it.uri }
        val grouped = items.groupBy { it.playlistId }
        playlists.map { p ->
            val rows = grouped[p.id].orEmpty().sortedBy { it.position }.mapNotNull { item -> songMap[item.songUri]?.let { item to it } }
            PlaylistSummary(
                playlist = p,
                count = rows.size,
                totalDurationMs = rows.sumOf { it.second.durationMs },
                firstSong = rows.firstOrNull()?.second
            )
        }
    }

    fun observeQueue(playlistId: Long): Flow<List<QueueRow>> = combine(
        queueDao.observe(playlistId), songDao.observeAll()
    ) { items, songs ->
        val map = songs.associateBy { it.uri }
        items.sortedBy { it.position }.mapNotNull { item -> map[item.songUri]?.let { QueueRow(item, it) } }
    }

    fun observeQueueItems(playlistId: Long): Flow<List<QueueItemEntity>> = queueDao.observe(playlistId)

    // ---------- 曲库扫描与同步 ----------
    suspend fun scanDevice(): List<SongEntity> {
        val scanned = scanner.scanDevice()
        db.withTransaction {
            songDao.deleteScanned()
            if (scanned.isNotEmpty()) songDao.upsertAll(scanned)
        }
        return scanned
    }

    suspend fun scanTree(treeUri: Uri): List<SongEntity> {
        val found = scanner.scanDocumentTree(treeUri)
        if (found.isNotEmpty()) songDao.upsertAll(found)
        return found
    }

    suspend fun getSong(uri: String): SongEntity? = songDao.get(uri)

    // ---------- 歌单 CRUD ----------
    suspend fun createPlaylist(name: String): Long {
        val clean = name.trim().take(40).ifBlank { throw IllegalArgumentException("歌单名不能为空") }
        return playlistDao.insert(PlaylistEntity(name = clean))
    }

    suspend fun renamePlaylist(id: Long, name: String) {
        val clean = name.trim().take(40).ifBlank { throw IllegalArgumentException("歌单名不能为空") }
        playlistDao.rename(id, clean, System.currentTimeMillis())
    }

    suspend fun deletePlaylist(id: Long) {
        db.withTransaction {
            playlistDao.delete(id)
            queueDao.deleteByPlaylist(id)
        }
        if (_activePlaylistId.value == id) setActivePlaylist(null)
    }

    private suspend fun rewrite(playlistId: Long, rows: List<QueueItemEntity>) {
        // 两阶段：先写负的临时位置，避开 (playlistId, position) 唯一索引的瞬时冲突。
        rows.forEachIndexed { i, row -> queueDao.updateAll(listOf(row.copy(position = -(i + 1))) ) }
        rows.forEachIndexed { i, row -> queueDao.updateAll(listOf(row.copy(position = i))) }
        playlistDao.touch(playlistId, System.currentTimeMillis())
    }

    private suspend fun normalized(playlistId: Long): List<QueueItemEntity> =
        queueDao.get(playlistId).sortedBy { it.position }

    // ---------- 队列 occurrence 操作 ----------
    suspend fun addOccurrence(playlistId: Long, songUri: String): Long = db.withTransaction {
        val next = queueDao.maxPosition(playlistId) + 1
        val id = queueDao.insert(QueueItemEntity(playlistId = playlistId, songUri = songUri, position = next))
        playlistDao.touch(playlistId, System.currentTimeMillis())
        id
    }

    /** 在当前出现项下方再插入同一首歌的一份；两项 songUri 相同、id 不同。 */
    suspend fun insertCopyBelow(queueItemId: Long): Long = db.withTransaction {
        val all = queueDao.getAll()
        val target = all.firstOrNull { it.id == queueItemId } ?: throw IllegalArgumentException("队列项已不存在")
        val rows = all.filter { it.playlistId == target.playlistId }.sortedBy { it.position }.toMutableList()
        val index = rows.indexOfFirst { it.id == queueItemId }
        rows.forEachIndexed { i, row -> queueDao.updateAll(listOf(row.copy(position = -(i + 1)))) }
        val new = QueueItemEntity(playlistId = target.playlistId, songUri = target.songUri, position = index + 1)
        val newId = queueDao.insert(new)
        // The pure ordering rule is unit-tested; the new row gets its own database ID.
        val expected = QueueLogic.insertCopyBelow(rows.map { it.id }, queueItemId)
        val finalRows = rows.toMutableList().apply { add(index + 1, new.copy(id = newId)) }
        check(finalRows.map { if (it.id == newId) queueItemId else it.id } == expected)
        finalRows.forEachIndexed { i, row -> queueDao.updateAll(listOf(row.copy(position = i))) }
        playlistDao.touch(target.playlistId, System.currentTimeMillis())
        newId
    }

    suspend fun copyToEnd(queueItemId: Long): Long {
        val target = queueDao.getItem(queueItemId) ?: throw IllegalArgumentException("队列项已不存在")
        return addOccurrence(target.playlistId, target.songUri)
    }

    /** 仅清空所选歌单的播放队列，不删除歌单、曲库文件或播放历史。 */
    suspend fun clearQueue(playlistId: Long) = db.withTransaction {
        queueDao.deleteByPlaylist(playlistId)
        playlistDao.touch(playlistId, System.currentTimeMillis())
    }

    suspend fun removeOccurrence(queueItemId: Long) = db.withTransaction {
        val target = queueDao.getItem(queueItemId) ?: return@withTransaction
        queueDao.delete(queueItemId)
        rewrite(target.playlistId, normalized(target.playlistId))
    }

    suspend fun reorderQueue(playlistId: Long, orderedIds: List<Long>): Boolean = db.withTransaction {
        val rows = normalized(playlistId)
        val applied = QueueLogic.reorder(rows.map { it.id }, orderedIds) ?: return@withTransaction false
        val byId = rows.associateBy { it.id }
        rows.forEachIndexed { i, row -> queueDao.updateAll(listOf(row.copy(position = -(i + 1)))) }
        applied.forEachIndexed { i, id -> queueDao.updateAll(listOf(byId.getValue(id).copy(position = i))) }
        playlistDao.touch(playlistId, System.currentTimeMillis())
        true
    }

    suspend fun getQueue(playlistId: Long): List<QueueRow> {
        val songs = songDao.getAll().associateBy { it.uri }
        return queueDao.get(playlistId).sortedBy { it.position }.mapNotNull { item -> songs[item.songUri]?.let { QueueRow(item, it) } }
    }

    suspend fun getQueueItem(id: Long): QueueItemEntity? = queueDao.getItem(id)

    suspend fun getPlaylist(id: Long): PlaylistEntity? = playlistDao.get(id)

    suspend fun getAllPlaylists(): List<PlaylistEntity> = playlistDao.getAll()

    suspend fun findOccurrence(songUri: String): QueueItemEntity? = queueDao.firstOccurrence(songUri)

    /** 首次启动只创建空壳，不伪造歌曲；用户可随时改名或删除。 */
    suspend fun ensurePresetPlaylists() {
        if (prefs.getBoolean(KEY_PRESETS_SEEDED, false)) return
        if (playlistDao.getAll().isEmpty()) {
            listOf("我喜欢的音乐", "夜间循环", "学习专注").forEach { playlistDao.insert(PlaylistEntity(name = it)) }
        }
        prefs.edit().putBoolean(KEY_PRESETS_SEEDED, true).apply()
    }

    /** 首页点歌：把整个本地曲库增量同步进「全部歌曲」，返回该歌曲在这个歌单中的出现项。 */
    suspend fun ensureLibraryPlaylist(songUri: String): Pair<Long, Long>? {
        val allSongs = songDao.getAll()
        if (allSongs.none { it.uri == songUri }) return null
        val playlistId = db.withTransaction {
            val existing = playlistDao.getAll().firstOrNull { it.name == LIBRARY_PLAYLIST_NAME }
            val pid = existing?.id ?: playlistDao.insert(PlaylistEntity(name = LIBRARY_PLAYLIST_NAME))
            val rows = queueDao.get(pid)
            val present = rows.map { it.songUri }.toMutableSet()
            var next = queueDao.maxPosition(pid) + 1
            allSongs.forEach { song ->
                if (present.add(song.uri)) {
                    queueDao.insert(QueueItemEntity(playlistId = pid, songUri = song.uri, position = next))
                    next++
                }
            }
            playlistDao.touch(pid, System.currentTimeMillis())
            pid
        }
        val row = queueDao.get(playlistId).firstOrNull { it.songUri == songUri } ?: return null
        return playlistId to row.id
    }

    // ---------- 播放历史 ----------
    /**
     * 事件、月记、年记同一事务提交：不会出现历史已写而统计漏记的时间窗。
     * 只重算事件所在自然月/自然年，天然幂等；跨日、跨月、跨年、闰年和 DST 都由
     * 精确的本地时间边界与原始事件决定，全年计数不受 300 条历史显示窗口影响。
     */
    suspend fun addHistory(row: QueueRow, playlist: PlaylistEntity?) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            historyDao.insert(
                PlaybackHistoryEntity(
                    queueItemId = row.id,
                    songUri = row.song.uri,
                    title = row.song.title,
                    artist = row.song.artist,
                    album = row.song.album,
                    playlistId = playlist?.id,
                    playlistName = playlist?.name,
                    playedAt = now,
                    durationMs = row.song.durationMs
                )
            )
            val zone = ZoneId.systemDefault()
            val local = Instant.ofEpochMilli(now).atZone(zone)
            val month = MonthKey(local.year, local.monthValue)
            val nextMonth = month.next()
            val monthStart = ZonedDateTime.of(month.year, month.month, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
            val monthEnd = ZonedDateTime.of(nextMonth.year, nextMonth.month, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
            val yearStart = ZonedDateTime.of(local.year, 1, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
            val nextYear = ZonedDateTime.of(local.year + 1, 1, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
            notesDao.rebuildMonth(monthStart, monthEnd, now)
            notesDao.rebuildYear(yearStart, nextYear, now)
        }
    }

    /** 用户主动清空历史时一并清掉其月/年派生；永久报告是独立快照，绝不在此删除。 */
    suspend fun clearHistory() {
        db.withTransaction {
            historyDao.clear()
            notesDao.clearMonthly()
            notesDao.clearYearly()
        }
    }

    suspend fun getAllHistory(): List<PlaybackHistoryEntity> = historyDao.getAll()
    suspend fun getAllMonthlyNotes(): List<MonthlyNoteEntity> = notesDao.getAllMonthly()
    suspend fun getAllYearlyNotes(): List<YearlyNoteEntity> = notesDao.getAllYearly()

    // ---------- 永久分析报告 ----------
    suspend fun insertAnalysisReport(report: AnalysisReportEntity): Long = reportDao.insert(report)
    suspend fun deleteAnalysisReport(id: Long): Int = reportDao.deleteById(id)
    suspend fun getAllAnalysisReports(): List<AnalysisReportEntity> = reportDao.getAll()
    suspend fun getAnalysisReport(id: Long): AnalysisReportEntity? = reportDao.get(id)

    // ---------- 标签写回 ----------
    suspend fun editTags(uri: String, title: String, artist: String, album: String): EditOutcome {
        val cleanTitle = title.trim().ifBlank { throw IllegalArgumentException("标题不能为空") }
        val cleanArtist = artist.trim().ifBlank { "未知歌手" }
        val cleanAlbum = album.trim().ifBlank { "未知专辑" }
        val parsed = Uri.parse(uri)
        val verified = Mp3Tagger.writeBack(context, parsed, cleanTitle, cleanArtist, cleanAlbum)
        songDao.updateTags(uri, cleanTitle, cleanArtist, cleanAlbum)
        historyDao.updateTags(uri, cleanTitle, cleanArtist, cleanAlbum)
        var synced = parsed.authority != MediaStore.AUTHORITY
        if (parsed.authority == MediaStore.AUTHORITY) {
            // MediaScannerConnection 回调后 Provider 通常已刷新；短暂轮询拿到其最终行并回写本地缓存。
            repeat(12) {
                val actual = withContext(Dispatchers.IO) { queryMediaStoreTags(parsed) }
                if (actual != null && actual.title == cleanTitle && actual.artist == cleanArtist && actual.album == cleanAlbum) {
                    songDao.updateTags(uri, actual.title, actual.artist, actual.album)
                    historyDao.updateTags(uri, actual.title, actual.artist, actual.album)
                    synced = true
                    return EditOutcome(Mp3Tags(actual.title, actual.artist, actual.album, verified.durationMs), true)
                }
                delay(100)
            }
        }
        return EditOutcome(verified, synced)
    }

    private fun queryMediaStoreTags(uri: Uri): Mp3Tags? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION), null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            Mp3Tags(c.getString(0), c.getString(1), c.getString(2), c.getLong(3))
        }
    }.getOrNull()

    suspend fun requestWritePermission(context: Context, uri: Uri): android.content.IntentSender? {
        if (uri.authority != MediaStore.AUTHORITY) return null
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            return MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
        }
        return null
    }

    // ---------- 播放服务检查点（偏好存储，避免位置轮询写数据库） ----------
    fun setActivePlaylist(id: Long?) {
        _activePlaylistId.value = id
        prefs.edit().putLong(KEY_ACTIVE_PLAYLIST, id ?: -1L).apply()
    }

    fun activePlaylistIdSync(): Long? = prefs.getLong(KEY_ACTIVE_PLAYLIST, -1L).takeIf { it > 0 }

    data class PlaybackCheckpoint(
        val queueItemId: Long?,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val repeatMode: Int,
        val shuffleEnabled: Boolean
    )

    fun saveCheckpoint(queueItemId: Long?, positionMs: Long, playWhenReady: Boolean, repeatMode: Int, shuffleEnabled: Boolean) {
        prefs.edit()
            .putLong(KEY_LAST_ITEM, queueItemId ?: -1L)
            .putLong(KEY_LAST_POSITION, positionMs.coerceAtLeast(0))
            .putBoolean(KEY_PLAY_WHEN_READY, playWhenReady)
            .putInt(KEY_REPEAT_MODE, repeatMode)
            .putBoolean(KEY_SHUFFLE_ENABLED, shuffleEnabled)
            .apply()
    }

    fun readCheckpoint(): PlaybackCheckpoint = PlaybackCheckpoint(
        queueItemId = prefs.getLong(KEY_LAST_ITEM, -1L).takeIf { it > 0 },
        positionMs = prefs.getLong(KEY_LAST_POSITION, 0L).coerceAtLeast(0),
        playWhenReady = prefs.getBoolean(KEY_PLAY_WHEN_READY, false),
        repeatMode = prefs.getInt(KEY_REPEAT_MODE, -1),
        shuffleEnabled = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
    )

    companion object {
        private const val KEY_ACTIVE_PLAYLIST = "active_playlist"
        private const val KEY_LAST_ITEM = "last_item"
        private const val KEY_LAST_POSITION = "last_position"
        private const val KEY_PLAY_WHEN_READY = "play_when_ready"
        private const val KEY_REPEAT_MODE = "repeat_mode"
        private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
        private const val KEY_PRESETS_SEEDED = "presets_seeded"
        const val LIBRARY_PLAYLIST_NAME = "全部歌曲"
    }
}
