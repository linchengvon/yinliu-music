package com.yinliu.music.data

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import com.yinliu.music.domain.AudioFilterUpdate
import com.yinliu.music.domain.AudioLibraryPolicy
import com.yinliu.music.domain.LibraryScanOutcome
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import java.io.IOException
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

data class EditOutcome(val tags: Mp3Tags, val mediaStoreSynced: Boolean)
data class LibraryDeleteFailure(val title: String, val reason: String)
data class LibraryDeleteOutcome(
    val deletedUris: List<String>,
    val failures: List<LibraryDeleteFailure>,
    val removedQueueItemIds: Set<Long>
)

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
    private val candidateDao = db.tagCandidateDao()
    private val backupDao = db.tagBackupDao()
    private val scanner = MediaScanner(context)
    private val prefs = context.getSharedPreferences("yinliu_player", Context.MODE_PRIVATE)
    private val _activePlaylistId = MutableStateFlow(prefs.getLong(KEY_ACTIVE_PLAYLIST, -1L).takeIf { it > 0 })
    val activePlaylistId: StateFlow<Long?> = _activePlaylistId

    private val filterStore = AudioFilterStore(context)
    private val filterMutex = Mutex()
    private val _audioFilter = MutableStateFlow(filterStore.load())
    val audioFilter: StateFlow<AudioLibraryPolicy> = _audioFilter

    /** 含当前被隐藏的已发现条目，仅供本机识别范围管理，不直接作为可播放曲库。 */
    val allDiscoveredSongs: Flow<List<SongEntity>> = songDao.observeAll()
    val songs: Flow<List<SongEntity>> = combine(allDiscoveredSongs, _audioFilter) { all, policy ->
        all.filter(policy::allows)
    }
    val history: Flow<List<PlaybackHistoryEntity>> = historyDao.observeRecent(300)
    /** 统计用全量记录，不受历史页面 300 条上限截断。 */
    val allHistory: Flow<List<PlaybackHistoryEntity>> = historyDao.observeAll()
    val monthlyNotes: Flow<List<MonthlyNoteEntity>> = notesDao.observeMonthly()
    val yearlyNotes: Flow<List<YearlyNoteEntity>> = notesDao.observeYearly()
    val analysisReports: Flow<List<AnalysisReportEntity>> = reportDao.observeAll()

    val playlistSummaries: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observeAll(), queueDao.observeEveryItem(), songDao.observeAll(), _audioFilter
    ) { playlists, items, songs, policy ->
        val songMap = songs.filter(policy::allows).associateBy { it.uri }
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
        queueDao.observe(playlistId), songDao.observeAll(), _audioFilter
    ) { items, songs, policy ->
        val map = songs.filter(policy::allows).associateBy { it.uri }
        items.sortedBy { it.position }.mapNotNull { item -> map[item.songUri]?.let { QueueRow(item, it) } }
    }

    fun observeQueueItems(playlistId: Long): Flow<List<QueueItemEntity>> = combine(
        queueDao.observe(playlistId), songDao.observeAll(), _audioFilter
    ) { items, songs, policy ->
        val allowed = songs.asSequence().filter(policy::allows).map { it.uri }.toHashSet()
        items.filter { it.songUri in allowed }
    }

    /**
     * 规则只在本机落盘；随后移除歌单中出现项并重排位置。音频文件、播放历史、
     * 月记年记与永久报告不属于清理对象。序列化写入避免连续开关时丢失规则。
     */
    suspend fun updateAudioFilter(transform: (AudioLibraryPolicy) -> AudioLibraryPolicy): AudioFilterUpdate = filterMutex.withLock {
        val previous = _audioFilter.value
        val next = transform(previous).normalized()
        if (next == previous) return@withLock AudioFilterUpdate(previous, 0)
        val allSongs = songDao.getAll()
        val newlyHiddenCount = allSongs.count { previous.allows(it) && !next.allows(it) }
        val disallowedUris = allSongs.filterNot(next::allows).map { it.uri }
        var removedItemIds: Set<Long> = emptySet()
        try {
            db.withTransaction {
                if (!filterStore.save(next)) throw IOException("规则保存到本机失败")
                if (disallowedUris.isNotEmpty()) {
                    val removed = queueDao.getAll().filter { it.songUri in disallowedUris }
                    removedItemIds = removed.map { it.id }.toSet()
                    if (removed.isNotEmpty()) queueDao.deleteBySongUris(disallowedUris)
                    removed.map { it.playlistId }.distinct().forEach { playlistId ->
                        rewrite(playlistId, normalized(playlistId))
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching { filterStore.save(previous) }
            throw t
        }
        _audioFilter.value = next
        AudioFilterUpdate(next, newlyHiddenCount, removedItemIds)
    }

    // ---------- 曲库扫描与同步 ----------
    suspend fun scanDevice(): LibraryScanOutcome {
        val scanned = scanner.scanDevice()
        db.withTransaction {
            songDao.deleteScanned()
            if (scanned.isNotEmpty()) songDao.upsertAll(scanned)
        }
        val policy = _audioFilter.value
        val visible = scanned.count(policy::allows)
        return LibraryScanOutcome(visible = visible, hidden = scanned.size - visible)
    }

    suspend fun scanTree(treeUri: Uri): LibraryScanOutcome {
        val found = scanner.scanDocumentTree(treeUri)
        if (found.isNotEmpty()) songDao.upsertAll(found)
        val policy = _audioFilter.value
        val visible = found.count(policy::allows)
        return LibraryScanOutcome(visible = visible, hidden = found.size - visible)
    }

    suspend fun getSong(uri: String): SongEntity? = songDao.get(uri)?.takeIf(_audioFilter.value::allows)

    /**
     * 仅删除用户在多选管理中确认的音频。先逐个删除真实文件，再在一个事务里移除曲库、
     * 歌单出现项、元数据候选和撤回快照；播放历史与统计快照按用户可见的承诺保留。
     * 单个文件失败不会连带删除它的数据库记录，也不会阻止其他已成功删除的条目清理。
     */
    suspend fun deleteSongs(uris: List<String>): LibraryDeleteOutcome = withContext(Dispatchers.IO) {
        val wanted = uris.distinct()
        val songs = wanted.mapNotNull { songDao.get(it) }
        val deleted = ArrayList<String>()
        val failures = ArrayList<LibraryDeleteFailure>()
        for (song in songs) {
            val error = runCatching { deleteAudioFile(song.uri) }
                .getOrElse { it.message ?: "系统未允许删除" }
            if (error == null) deleted += song.uri
            else failures += LibraryDeleteFailure(song.title, error)
        }
        var removedItemIds: Set<Long> = emptySet()
        if (deleted.isNotEmpty()) {
            db.withTransaction {
                val rows = queueDao.getAll().filter { it.songUri in deleted }
                removedItemIds = rows.map { it.id }.toSet()
                val playlistIds = rows.map { it.playlistId }.distinct()
                deleted.chunked(SQLITE_BATCH).forEach { batch ->
                    queueDao.deleteBySongUris(batch)
                    candidateDao.deleteBySongUris(batch)
                    backupDao.deleteBySongUris(batch)
                }
                playlistIds.forEach { playlistId ->
                    rewrite(playlistId, normalized(playlistId))
                }
                deleted.chunked(SQLITE_BATCH).forEach { batch -> songDao.deleteByUris(batch) }
            }
        }
        LibraryDeleteOutcome(deleted, failures, removedItemIds)
    }

    /**
     * Android 11+ 删除 MediaStore 中其他应用拥有的音频前必须取得系统删除授权。
     * 返回 null 表示所选条目不含 MediaStore URI，可交给 deleteSongs 直接处理。
     */
    fun requestDeletePermissions(uris: List<String>): IntentSender? {
        if (Build.VERSION.SDK_INT < 30) return null
        val mediaUris = uris.distinct().mapNotNull { raw ->
            runCatching { Uri.parse(raw) }.getOrNull()?.takeIf { it.authority == MediaStore.AUTHORITY }
        }
        if (mediaUris.isEmpty()) return null
        return MediaStore.createDeleteRequest(context.contentResolver, mediaUris).intentSender
    }

    /** 成功时返回 null；返回的短句直接进入删除结果提示，不包含本机绝对路径。 */
    private fun deleteAudioFile(raw: String): String? {
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return "音频地址无效"
        return when (uri.scheme?.lowercase()) {
            "file" -> deleteAppOwnedFile(uri)
            "content" -> deleteContent(uri)
            else -> "不支持的音频来源，未删除"
        }
    }

    private fun deleteAppOwnedFile(uri: Uri): String? {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.canonicalFile
            ?: return "应用专属音乐目录不可用"
        val target = uri.path?.let { runCatching { File(it).canonicalFile }.getOrNull() }
            ?: return "音频文件路径无效"
        var parent = target.parentFile
        var inside = false
        while (parent != null) {
            if (parent == root) { inside = true; break }
            parent = parent.parentFile
        }
        if (!inside) return "只允许删除应用专属音乐目录内的文件"
        if (!target.exists()) return null
        if (!target.isFile) return "目标不是可删除的音频文件"
        return if (target.delete()) null else "系统未能删除文件"
    }

    private fun deleteContent(uri: Uri): String? {
        if (uri.authority == MediaStore.AUTHORITY) {
            val rows = runCatching { context.contentResolver.delete(uri, null, null) }
                .getOrElse { return it.message ?: "系统媒体库未允许删除" }
            if (rows > 0) return null
            // Provider 已看不到该行即视为已不存在；仍能查到则是明确的拒绝。
            val exists = runCatching {
                context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.moveToFirst() } == true
            }.getOrDefault(false)
            return if (exists) "系统媒体库拒绝删除" else null
        }
        val deletedByDocument = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            .getOrDefault(false)
        if (deletedByDocument) return null
        val deletedByResolver = runCatching { context.contentResolver.delete(uri, null, null) > 0 }
            .getOrDefault(false)
        if (deletedByResolver) return null
        val exists = runCatching { DocumentFile.fromSingleUri(context, uri)?.exists() == true }
            .getOrDefault(false)
        return if (exists) "文件提供方未允许删除，请重新授权该文件夹的编辑权限" else null
    }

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
        val song = songDao.get(songUri) ?: throw IllegalArgumentException("歌曲不在本地曲库")
        if (!_audioFilter.value.allows(song)) throw IllegalArgumentException("该音频已被识别规则屏蔽")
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
        val policy = _audioFilter.value
        val songs = songDao.getAll().filter(policy::allows).associateBy { it.uri }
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
        val policy = _audioFilter.value
        val allSongs = songDao.getAll().filter(policy::allows)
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
        return requestWritePermissions(context, listOf(uri))
    }

    /** One system consent sheet can cover every MediaStore file in an AI candidate batch. */
    suspend fun requestWritePermissions(context: Context, uris: List<Uri>): android.content.IntentSender? {
        val mediaUris = uris.distinct().filter { it.authority == MediaStore.AUTHORITY }
        if (mediaUris.isEmpty()) return null
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            return MediaStore.createWriteRequest(context.contentResolver, mediaUris).intentSender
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
        private const val SQLITE_BATCH = 400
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
