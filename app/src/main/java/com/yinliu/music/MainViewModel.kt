package com.yinliu.music

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.yinliu.music.data.MusicRepository
import com.yinliu.music.data.PlaybackHistoryEntity
import com.yinliu.music.data.PlaylistSummary
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import com.yinliu.music.extension.AudioLibraryEvents
import com.yinliu.music.extension.MusicExtension
import com.yinliu.music.playback.PlaybackCommands
import com.yinliu.music.playback.PlaybackService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PlayerUi(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val currentItemId: Long? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercent: Int = 0,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val shuffleEnabled: Boolean = false
)

data class PendingTagEdit(val uri: String, val title: String, val artist: String, val album: String)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class LaunchWritePermission(val sender: IntentSender) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    application: Application,
    private val repository: MusicRepository,
    extensionBindings: Set<@JvmSuppressWildcards MusicExtension>,
    @Suppress("UNUSED_PARAMETER") savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val app = application
    val extensions: List<MusicExtension> = extensionBindings.sortedBy { it.id }

    val songs: StateFlow<List<SongEntity>> = repository.songs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<PlaybackHistoryEntity>> = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlistSummaries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val activePlaylistId: StateFlow<Long?> = repository.activePlaylistId
    val queue: StateFlow<List<QueueRow>> = repository.activePlaylistId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeQueue(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _player = MutableStateFlow(PlayerUi())
    val player: StateFlow<PlayerUi> = _player.asStateFlow()
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _editingTags = MutableStateFlow(false)
    val editingTags: StateFlow<Boolean> = _editingTags.asStateFlow()

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var pendingTagEdit: PendingTagEdit? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refreshPlayer(player)
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            message("播放出错：${error.errorCodeName}")
        }
    }

    fun queueFor(playlistId: Long) = repository.observeQueue(playlistId)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.ensurePresetPlaylists() }
                .onFailure { message("初始化预设歌单失败：${it.message}") }
        }
        connectController()
        viewModelScope.launch {
            while (isActive) {
                controller?.let { refreshPlayer(it) }
                delay(300)
            }
        }
        // 可选扩展只通过中立事件通知；公开构建没有任何发送者。
        viewModelScope.launch {
            AudioLibraryEvents.imports.collect { treeUri ->
                while (_scanning.value) delay(100)
                if (treeUri == null) scanDevice() else importTree(treeUri)
            }
        }
    }

    private fun connectController() {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { c ->
                controller = c
                c.addListener(playerListener)
                refreshPlayer(c)
            }.onFailure { message("播放器连接失败：${it.message}") }
        }, androidx.core.content.ContextCompat.getMainExecutor(app))
    }

    private fun refreshPlayer(source: Player? = controller) {
        if (source == null) return
        val duration = source.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val id = source.currentMediaItem?.mediaId?.toLongOrNull()
        val next = PlayerUi(
            connected = true,
            isPlaying = source.isPlaying,
            playWhenReady = source.playWhenReady,
            isBuffering = source.playbackState == Player.STATE_BUFFERING,
            currentItemId = id,
            positionMs = source.currentPosition.coerceAtLeast(0),
            durationMs = duration,
            bufferedPercent = source.bufferedPercentage.coerceIn(0, 100),
            repeatMode = source.repeatMode,
            shuffleEnabled = source.shuffleModeEnabled
        )
        if (_player.value != next) _player.value = next
    }

    private fun message(text: String) {
        _events.tryEmit(UiEvent.Message(text))
    }

    private fun sendSync(
        c: MediaController,
        playlistId: Long,
        anchorId: Long? = null,
        startId: Long? = null,
        autoPlay: Boolean? = null
    ) {
        val extras = Bundle().apply {
            putLong(PlaybackCommands.EXTRA_PLAYLIST_ID, playlistId)
            if (anchorId != null) putLong(PlaybackCommands.EXTRA_ANCHOR_ID, anchorId)
            if (startId != null) putLong(PlaybackCommands.EXTRA_START_ID, startId)
            if (autoPlay != null) putBoolean(PlaybackCommands.EXTRA_AUTOPLAY, autoPlay)
        }
        c.sendCustomCommand(PlaybackCommands.SYNC_QUEUE, extras)
    }

    // ---------- 播放控制 ----------
    fun playOccurrence(playlistId: Long, queueItemId: Long) {
        val c = controller
        if (c == null) { message("播放器正在启动，请稍后再试"); return }
        sendSync(c, playlistId, startId = queueItemId)
    }

    fun playFromLibrary(songUri: String) {
        viewModelScope.launch {
            val pair = runCatching { withContext(Dispatchers.IO) { repository.ensureLibraryPlaylist(songUri) } }.getOrNull()
            val c = controller
            if (pair == null || c == null) { message("歌曲已不在曲库，请重新扫描"); return@launch }
            sendSync(c, pair.first, startId = pair.second)
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
            c.play()
        }
    }

    // seekToNext/Previous 会尊重随机与循环模式；seekToNextMediaItem 按时间线线性移动，会绕过随机。
    fun next() { controller?.seekToNext() }

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 3_000) c.seekTo(0) else c.seekToPrevious()
    }

    fun seekToFraction(fraction: Float) {
        val c = controller ?: return
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        c.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong().coerceAtLeast(0))
        refreshPlayer(c)
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    // ---------- 队列 ----------
    fun removeOccurrence(playlistId: Long, queueItemId: Long) {
        viewModelScope.launch {
            val c = controller
            val active = repository.activePlaylistId.value == playlistId
            val currentId = c?.currentMediaItem?.mediaId?.toLongOrNull()
            val wasPlaying = c?.playWhenReady == true && c.playbackState != Player.STATE_ENDED
            val before = withContext(Dispatchers.IO) { repository.getQueue(playlistId) }
            val oldIndex = before.indexOfFirst { it.id == queueItemId }
            val removed = withContext(Dispatchers.IO) { runCatching { repository.removeOccurrence(queueItemId) } }
            if (removed.isFailure) { message("移除失败：${removed.exceptionOrNull()?.message}"); return@launch }
            if (!active || c == null) return@launch
            val after = withContext(Dispatchers.IO) { repository.getQueue(playlistId) }
            when {
                currentId == null -> if (after.isNotEmpty()) sendSync(c, playlistId, anchorId = after.first().id, autoPlay = false)
                currentId != queueItemId -> sendSync(c, playlistId, anchorId = currentId, autoPlay = null)
                else -> {
                    val next = after.getOrNull(oldIndex.coerceAtLeast(0))
                        ?: if (c.repeatMode == Player.REPEAT_MODE_ALL && after.isNotEmpty()) after.first() else null
                    if (next != null) sendSync(c, playlistId, anchorId = next.id, autoPlay = wasPlaying)
                    else {
                        val fallback = after.getOrNull((oldIndex - 1).coerceAtLeast(0))
                        sendSync(c, playlistId, anchorId = fallback?.id ?: 0L, autoPlay = false)
                    }
                }
            }
            message(if (currentId == queueItemId) "已从队列移除当前歌曲" else "已从队列移除")
        }
    }

    fun duplicateOccurrence(queueItemId: Long) {
        viewModelScope.launch {
            val pid = withContext(Dispatchers.IO) { repository.getQueueItem(queueItemId)?.playlistId }
            val newId = withContext(Dispatchers.IO) { runCatching { repository.insertCopyBelow(queueItemId) }.getOrNull() }
            if (pid == null || newId == null) { message("插入副本失败"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == pid) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, pid, anchorId = currentId ?: newId, autoPlay = null)
            }
            message("已在下一行插入同一首歌的副本")
        }
    }

    fun copyOccurrenceToEnd(queueItemId: Long) {
        viewModelScope.launch {
            val pid = withContext(Dispatchers.IO) { repository.getQueueItem(queueItemId)?.playlistId }
            val newId = withContext(Dispatchers.IO) { runCatching { repository.copyToEnd(queueItemId) }.getOrNull() }
            if (pid == null || newId == null) { message("复制到末尾失败"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == pid) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, pid, anchorId = currentId ?: newId, autoPlay = null)
            }
            message("已复制一份到队列末尾")
        }
    }

    fun reorderQueue(playlistId: Long, orderedIds: List<Long>) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { repository.reorderQueue(playlistId, orderedIds) }.getOrDefault(false) }
            if (!ok) { message("队列已变化，请重新拖动排序"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == playlistId) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                if (currentId != null) sendSync(c, playlistId, anchorId = currentId, autoPlay = null)
            }
        }
    }

    fun addToPlaylist(playlistId: Long, songUri: String) {
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) { runCatching { repository.addOccurrence(playlistId, songUri) } }
            if (newId.isFailure) { message("添加失败：${newId.exceptionOrNull()?.message}"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == playlistId) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, playlistId, anchorId = currentId ?: newId.getOrThrow(), autoPlay = null)
            }
            message("已加入歌单，同一首歌可以重复添加")
        }
    }

    // ---------- 歌单 ----------
    fun createPlaylist(name: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.createPlaylist(name) } }
                .onSuccess { message("歌单「${name.trim().take(40)}」已创建") }
                .onFailure { message(it.message ?: "创建歌单失败") }
        }
    }

    fun renamePlaylist(id: Long, name: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.renamePlaylist(id, name) } }
                .onSuccess { message("歌单已重命名") }
                .onFailure { message(it.message ?: "重命名失败") }
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            val wasActive = repository.activePlaylistId.value == id
            val result = withContext(Dispatchers.IO) { runCatching { repository.deletePlaylist(id) } }
            if (result.isFailure) { message("删除歌单失败：${result.exceptionOrNull()?.message}"); return@launch }
            if (wasActive) {
                controller?.let { c ->
                    c.stop()
                    c.clearMediaItems()
                    refreshPlayer(c)
                }
                message("歌单已删除，当前播放已停止")
            } else message("歌单已删除，正在播放的歌曲不受影响")
        }
    }

    // ---------- 历史回放 ----------
    fun replayHistory(entry: PlaybackHistoryEntity) {
        viewModelScope.launch {
            val c = controller
            if (c == null) { message("播放器正在启动，请稍后再试"); return@launch }
            val item = withContext(Dispatchers.IO) { entry.queueItemId?.let { repository.getQueueItem(it) } }
            val playlist = item?.let { withContext(Dispatchers.IO) { repository.getPlaylist(it.playlistId) } }
            if (item != null && playlist != null) {
                sendSync(c, playlist.id, startId = item.id)
                return@launch
            }
            val exists = withContext(Dispatchers.IO) { repository.getSong(entry.songUri) != null }
            if (!exists) { message("歌曲已不在本地曲库，历史快照仍为你保留"); return@launch }
            val pid = withContext(Dispatchers.IO) {
                val existing = repository.getAllPlaylists().firstOrNull { it.name == "历史回放" }?.id
                val id = existing ?: repository.createPlaylist("历史回放")
                id to repository.addOccurrence(id, entry.songUri)
            }
            sendSync(c, pid.first, startId = pid.second)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.clearHistory() } }
                .onSuccess { message("播放历史已清空") }
                .onFailure { message("清空历史失败：${it.message}") }
        }
    }

    // ---------- 扫描导入 ----------
    fun scanDevice() {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { withContext(Dispatchers.IO) { repository.scanDevice() } }
                .onSuccess { message("扫描完成：发现 ${it.size} 首本地音频") }
                .onFailure { message("扫描失败：${it.message}") }
            _scanning.value = false
        }
    }

    fun importTree(treeUri: Uri) {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { withContext(Dispatchers.IO) { repository.scanTree(treeUri) } }
                .onSuccess { message("文件夹导入完成：新增或更新 ${it.size} 首音频") }
                .onFailure { message("导入失败：${it.message}") }
            _scanning.value = false
        }
    }

    // ---------- MP3 标签编辑 ----------
    fun requestTagEdit(uri: String, title: String, artist: String, album: String) {
        if (_editingTags.value) return
        if (title.isBlank()) { message("标题不能为空"); return }
        val pending = PendingTagEdit(uri, title.trim(), artist.trim(), album.trim())
        pendingTagEdit = pending
        viewModelScope.launch {
            val sender = runCatching {
                withContext(Dispatchers.IO) { repository.requestWritePermission(app, Uri.parse(uri)) }
            }.getOrNull()
            if (sender != null) _events.emit(UiEvent.LaunchWritePermission(sender)) else commitTagEdit(pending)
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        val pending = pendingTagEdit ?: return
        if (!granted) { pendingTagEdit = null; message("未授予写入权限，标签保持不变"); return }
        commitTagEdit(pending)
    }

    private fun commitTagEdit(pending: PendingTagEdit) {
        if (_editingTags.value) return
        viewModelScope.launch {
            _editingTags.value = true
            runCatching {
                withContext(Dispatchers.IO) { repository.editTags(pending.uri, pending.title, pending.artist, pending.album) }
            }.onSuccess { outcome ->
                // Media3 只有在 Timeline 更新时才重新发布会话元数据；Room 改名本身不会通知播放器。
                controller?.sendCustomCommand(PlaybackCommands.REFRESH_METADATA, Bundle.EMPTY)
                message(
                    if (outcome.mediaStoreSynced) "标签已写回 MP3，并刷新媒体库与曲库"
                    else "MP3 文件与曲库已更新；系统媒体库索引稍后完成"
                )
            }.onFailure { message("${it.message ?: "标签写入失败"}；曲库保留原标签") }
            _editingTags.value = false
            pendingTagEdit = null
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }
}
