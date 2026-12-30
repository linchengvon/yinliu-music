package com.yinliu.music.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.yinliu.music.MainActivity
import com.yinliu.music.data.MusicRepository
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * 唯一播放实例：ExoPlayer + MediaSessionService。
 * 队列与每次出现都由 Room 的 queueItemId 决定；Media3 负责解码、音频焦点、通知与系统/蓝牙媒体控制。
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {
    @Inject lateinit var repository: MusicRepository

    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val syncMutex = Mutex()
    private var checkpointJob: Job? = null
    private var currentPlaylistId: Long? = null
    private var isReady = false

    // 历史只在 isPlaying 真正变 true 时落库；generation 区分切歌、自然循环与重建。
    private var historyGeneration = 1L
    private var recordedGeneration = -1L
    private var lastObservedItemId: Long? = null

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // 某些外部工具把真正的 MP4/AAC 加上 ID3 前缀并标成 .mp3，默认嗅探会误选 MP3 提取器，
        // 报 ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED。仅在数据源读取线程识别并跳过这种前缀，
        // 原文件保持不变；普通本地 MP3/M4A 的位置与长度完全不变。
        val mediaDataSourceFactory = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this),
            Id3Mp4DataSourceResolver(this)
        )
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(mediaDataSourceFactory))
            .build()
            .apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
            repeatMode = Player.REPEAT_MODE_ALL
            shuffleModeEnabled = false
        }
        player.addListener(playerListener)
        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                if (!isTrustedController(controller)) {
                    return MediaSession.ConnectionResult.reject()
                }
                val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                // 队列同步只开放给本应用；系统/蓝牙控制器只获得标准播放命令。
                if (isOwnController(controller)) {
                    commands.add(PlaybackCommands.SYNC_QUEUE)
                    commands.add(PlaybackCommands.REFRESH_METADATA)
                }
                return builder.setAvailableSessionCommands(commands.build()).build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (!isOwnController(controller)) {
                    return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                }
                if (customCommand.customAction == PlaybackCommands.ACTION_SYNC_QUEUE) {
                    val playlistId = args.getLong(PlaybackCommands.EXTRA_PLAYLIST_ID, -1L)
                    val anchorId = args.getLong(PlaybackCommands.EXTRA_ANCHOR_ID, -1L)
                    val startId = args.getLong(PlaybackCommands.EXTRA_START_ID, -1L)
                    val autoPlay = if (args.containsKey(PlaybackCommands.EXTRA_AUTOPLAY)) args.getBoolean(PlaybackCommands.EXTRA_AUTOPLAY) else null
                    if (playlistId > 0) {
                        scope.launch {
                            syncMutex.withLock { applySync(playlistId, anchorId, startId.takeIf { it > 0 }, autoPlay) }
                        }
                    }
                } else if (customCommand.customAction == PlaybackCommands.ACTION_REFRESH_METADATA) {
                    // 标签写回后只替换 Timeline 中对应项的 MediaMetadata，不重新 setMediaItems，
                    // 从而保留正在播放的位置、缓冲/播放状态与随机访问顺序。
                    scope.launch {
                        syncMutex.withLock { refreshMetadataFromRepository() }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }
        mediaSession = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setSessionActivity(openAppIntent())
            .build()
        scope.launch {
            syncMutex.withLock { restoreCheckpoint() }
            isReady = true
        }
        checkpointJob = scope.launch {
            while (isActive) {
                delay(1000)
                if (isReady) saveCheckpoint()
            }
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun isOwnController(controller: MediaSession.ControllerInfo): Boolean =
        controller.uid == Process.myUid() && controller.packageName == packageName

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun isTrustedController(controller: MediaSession.ControllerInfo): Boolean =
        isOwnController(controller) || controller.isTrusted

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession?.takeIf { runCatching { isTrustedController(controllerInfo) }.getOrDefault(false) }

    private suspend fun restoreCheckpoint() {
        val playlistId = repository.activePlaylistIdSync() ?: return
        currentPlaylistId = playlistId
        val queue = repository.getQueue(playlistId)
        if (queue.isEmpty()) return
        val saved = repository.readCheckpoint()
        val savedId = saved.queueItemId
        val idx = queue.indexOfFirst { it.id == savedId }.takeIf { it >= 0 } ?: 0
        val pos = if (queue[idx].id == savedId) saved.positionMs else 0L
        val restoredRepeat = when (saved.repeatMode) {
            Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> saved.repeatMode
            else -> Player.REPEAT_MODE_ALL
        }
        player.repeatMode = restoredRepeat
        player.shuffleModeEnabled = saved.shuffleEnabled
        materialize(queue, idx, pos, autoPlay = false, rotateHistory = false)
        ScopeLog.d("restored playlist=$playlistId, item=${queue[idx].id}, position=$pos, repeat=$restoredRepeat, shuffle=${saved.shuffleEnabled} (paused)")
    }

    private suspend fun applySync(playlistId: Long, anchorId: Long, startId: Long?, requestedAutoPlay: Boolean?) {
        val oldId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val oldPosition = player.currentPosition.coerceAtLeast(0)
        val oldPlayWhenReady = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        currentPlaylistId = playlistId
        repository.setActivePlaylist(playlistId)
        val queue = repository.getQueue(playlistId)
        if (queue.isEmpty()) {
            player.stop()
            player.clearMediaItems()
            lastObservedItemId = null
            repository.saveCheckpoint(null, 0, false, player.repeatMode, player.shuffleModeEnabled)
            return
        }
        val requestedId = startId ?: anchorId.takeIf { it > 0 }
        val found = requestedId?.let { id -> queue.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
        val index = found ?: 0
        val chosen = queue[index]
        val isExplicitStart = startId != null
        val isSameItem = chosen.id == oldId
        val position = if (!isExplicitStart && isSameItem) oldPosition else 0L
        // 显式点播自动播放；结构变化保留当前状态；删除当前项由 UI 明确指定 autoPlay。
        val autoPlay = requestedAutoPlay ?: if (isExplicitStart) true else oldPlayWhenReady
        materialize(queue, index, position, autoPlay, rotateHistory = isExplicitStart)
    }

    private fun metadataFor(song: SongEntity): MediaMetadata = MediaMetadata.Builder()
        .setTitle(song.title)
        .setArtist(song.artist)
        .setAlbumTitle(song.album)
        .setArtworkUri(song.artworkUri?.let { android.net.Uri.parse(it) })
        .setIsPlayable(true)
        .build()

    private suspend fun refreshMetadataFromRepository() {
        val playlistId = currentPlaylistId ?: return
        val rowsById = repository.getQueue(playlistId).associateBy { it.id }
        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val row = rowsById[item.mediaId.toLongOrNull() ?: continue] ?: continue
            val metadata = metadataFor(row.song)
            if (item.mediaMetadata != metadata) {
                player.replaceMediaItem(i, item.buildUpon().setMediaMetadata(metadata).build())
            }
        }
    }

    private fun materialize(queue: List<QueueRow>, index: Int, position: Long, autoPlay: Boolean, rotateHistory: Boolean) {
        val items = queue.map { row ->
            val song = row.song
            MediaItem.Builder()
                .setMediaId(row.id.toString())
                .setUri(song.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title).setArtist(song.artist).setAlbumTitle(song.album)
                        .setArtworkUri(song.artworkUri?.let { android.net.Uri.parse(it) }).setIsPlayable(true).build()
                )
                .build()
        }
        val repeat = player.repeatMode
        val shuffle = player.shuffleModeEnabled
        val safePosition = position.coerceAtLeast(0)
        player.setMediaItems(items, index.coerceIn(0, items.lastIndex), safePosition)
        player.repeatMode = repeat
        player.shuffleModeEnabled = shuffle
        player.prepare()
        player.playWhenReady = autoPlay
        if (rotateHistory) {
            historyGeneration++
        }
    }

    private fun maybeRecordHistory() {
        if (!player.isPlaying) return
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        if (recordedGeneration == historyGeneration) return
        val generation = historyGeneration
        recordedGeneration = generation
        scope.launch {
            runCatching {
                val item = repository.getQueueItem(id) ?: return@runCatching
                val song = repository.getSong(item.songUri) ?: return@runCatching
                val playlist = repository.getPlaylist(item.playlistId)
                val row = QueueRow(item, song)
                repository.addHistory(row, playlist)
                Log.d(TAG, "history recorded item=${row.id} playlist=${playlist?.id} generation=$generation")
            }.onFailure { Log.w(TAG, "history record failed: ${it.message}") }
        }
    }

    private fun saveCheckpoint() {
        // 在恢复完成前忽略播放器初始化/恢复模式时触发的回调，避免覆盖上次的检查点。
        if (!::player.isInitialized || !isReady) return
        val id = player.currentMediaItem?.mediaId?.toLongOrNull()
        repository.saveCheckpoint(
            id,
            player.currentPosition.coerceAtLeast(0),
            player.playWhenReady && player.playbackState != Player.STATE_ENDED,
            player.repeatMode,
            player.shuffleModeEnabled
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.toLongOrNull()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || (id != null && id != lastObservedItemId)) {
                historyGeneration++
            }
            lastObservedItemId = id
            maybeRecordHistory()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) maybeRecordHistory()
            saveCheckpoint()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                maybeRecordHistory()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) = saveCheckpoint()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = saveCheckpoint()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = saveCheckpoint()
    }

    override fun onDestroy() {
        if (::player.isInitialized) {
            saveCheckpoint()
            player.removeListener(playerListener)
        }
        checkpointJob?.cancel()
        mediaSession?.release()
        mediaSession = null
        if (::player.isInitialized) player.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "YinLiuPlayback"
        private object ScopeLog {
            fun d(message: String) { Log.d(TAG, message) }
        }
    }
}
